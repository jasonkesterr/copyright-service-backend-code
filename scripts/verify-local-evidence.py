"""Verify the four pinned RustFS objects independently of the application and payment peer."""
import base64
from datetime import datetime, timezone
import hashlib
import json
from pathlib import Path
import runpy
import subprocess
import tempfile

payment = runpy.run_path(str(Path(__file__).with_name("smoke-payment.py")))
require, db = payment["require"], payment["database"]


def stored_objects(pins):
    # Pass the keys over stdin to the one-shot helper. Keep the CLI on the private
    # Compose endpoint. Headers and deposited bytes stay out of console output.
    lines = []
    for key, version in pins:
        require(key and version and not any(c.isspace() for c in key + version), "Invalid pin")
        lines.append(key + " " + version)
    cmd = ["docker", "compose", "--parallel", "1", "-p", "ukcs-payment-test",
           "-f", "docker-compose.yml", "-f", "infra/payment-test.yml",
           "run", "--rm", "--no-deps", "--pull", "never", "-T", "--entrypoint", "/bin/sh",
           "buckets", "-ec", """
        while read -r object version; do
            aws --endpoint-url http://storage:9000 s3api get-object --bucket copyright-vault \
              --key "$object" --version-id "$version" /tmp/content --output json > /tmp/metadata
            base64 -w0 /tmp/metadata
            echo
            aws --endpoint-url http://storage:9000 s3api get-object-retention --bucket copyright-vault --key "$object" --version-id "$version" --output json > /tmp/retention
            base64 -w0 /tmp/retention
            echo
            base64 -w0 /tmp/content
            echo
        done
        """]
    result = subprocess.run(cmd, input=("\n".join(lines) + "\n").encode(),
                            cwd=payment["root"], capture_output=True, check=True, timeout=240)
    parts = result.stdout.splitlines()
    require(len(parts) == 3 * len(pins), "Missing pinned object")
    data = []
    for n, (_, version) in enumerate(pins):
        metadata = json.loads(base64.b64decode(parts[3*n], validate=True))
        require(metadata.get("VersionId") == version, "Wrong object version")
        retention = json.loads(base64.b64decode(parts[3*n+1], validate=True))["Retention"]
        require(retention.get("Mode") == "COMPLIANCE", "Object Lock not confirmed")
        until = datetime.fromisoformat(retention["RetainUntilDate"].replace("Z", "+00:00"))
        require(until > datetime.now(timezone.utc), "Object retention expired")
        data.append(base64.b64decode(parts[3*n+2], validate=True))
    return data


def main():
    payment["guard"]()
    row = json.loads(db("""select row_to_json(p) from (
        select manifest,manifest_key,manifest_version,manifest_sha256,manifest_sha512,
               timestamp_key,timestamp_version,certificate_key,certificate_version
        from evidence.evidence_certificate where status='VALID'
        ) p"""))
    manifest = json.loads(row["manifest"])
    file, = manifest["files"]
    pins = [(row[k + "_key"], row[k + "_version"]) for k in ("manifest","timestamp","certificate")]
    pins.append(("evidence/" + manifest["versionId"] + "/" + file["id"], file["objectVersion"]))
    content, timestamp, certificate, original = stored_objects(pins)
    require(content == row["manifest"].encode(), "Manifest differs from database")
    require(original == b"Copyright Service local verification", "Incorrect original file")
    require(len(original) == file["byteSize"], "File size mismatch")
    for digest in ("sha256", "sha512"):
        require(hashlib.new(digest, original).hexdigest() == file[digest], "File digest mismatch")
        require(hashlib.new(digest, content).hexdigest() == row["manifest_" + digest],
                "Manifest digest mismatch")
    print("All four pinned versions, COMPLIANCE retention and file/manifest digests match.")
    with tempfile.TemporaryDirectory() as d:
        token, data, pdf = [Path(d) / name for name in ("timestamp", "manifest", "certificate.pdf")]
        token.write_bytes(timestamp)
        data.write_bytes(content)
        pdf.write_bytes(certificate)
        verify = ["openssl", "ts", "-verify", "-token_in", "-in", str(token), "-data", str(data),
                  "-CAfile", str(payment["root"] / "secrets/tsa/ca.crt")]
        subprocess.run(verify, capture_output=True, check=True)
        data.write_bytes(content + b" ")
        require(subprocess.run(verify, capture_output=True).returncode != 0,
                "Modified manifest accepted")
        text = subprocess.check_output(["pdftotext", str(pdf), "-"])
        require(row["manifest_sha256"].encode() in text, "Certificate manifest mismatch")
    print("Local RFC 3161 timestamp verified, modified manifest rejected, certificate hash matched.")


if __name__ == "__main__":
    try:
        main()
    except (ValueError, KeyError, OSError, subprocess.SubprocessError) as error:
        raise SystemExit("Local evidence check failed: " + type(error).__name__) from None
