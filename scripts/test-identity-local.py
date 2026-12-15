"""Run real Keycloak and the packaged API using an isolated disposable Compose project."""
import base64
import json
import os
from pathlib import Path
import runpy
import secrets
import socket
import subprocess
import sys
import tempfile
import time
from urllib.error import URLError

ROOT = Path(__file__).resolve().parents[1]
JAR = ROOT / "target/copyright-service-0.0.1-SNAPSHOT.jar"
PROVIDER = ROOT / "target/copyright-service-0.0.1-SNAPSHOT-keycloak-provider.jar"
PROJECT = "ukcs-identity-" + secrets.token_hex(5)
IDENTITY = runpy.run_path(str(ROOT / "scripts/smoke-identity.py"))
require = IDENTITY["require"]


def preflight():
    require(JAR.is_file() and PROVIDER.is_file(), "Build both JARs first")
    require((ROOT / "secrets/local.p12").is_file() and (ROOT / "secrets/tsa/ca.crt").is_file(),
            "Development signing fixtures required")
    for port in (55433, 8080, 9081, 8081, 1025, 8025, 9000, 9001):
        with socket.socket() as s:
            require(s.connect_ex(("127.0.0.1", port)) != 0, f"Local port {port} is in use")
    # Docker is the only local service we need before starting the fixture.
    endpoint = subprocess.check_output(
        ["docker", "context", "inspect", "--format", "{{.Endpoints.docker.Host}}"],
        text=True).strip()
    require(os.environ.get("DOCKER_HOST", endpoint).startswith("unix://")
            and endpoint.startswith("unix://"), "A local Unix Docker socket is required")


def ready(url, timeout):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        try:
            with IDENTITY["isolated"].open(url, timeout=20) as response:
                if response.status == 200:
                    return
        except (URLError, OSError):
            pass
        time.sleep(4)
    raise SystemExit("Local service readiness timed out")


def application(values, signing_password):
    env = {key: values[key] for key in ("DB_PASSWORD", "OIDC_CLIENT_SECRET",
                                       "AWS_ACCESS_KEY_ID", "AWS_SECRET_ACCESS_KEY")}
    env.update(PATH=os.environ["PATH"], AWS_REGION="eu-west-2", AWS_EC2_METADATA_DISABLED="true",
               AWS_CONFIG_FILE="/dev/null", AWS_SHARED_CREDENTIALS_FILE="/dev/null",
               SPRING_PROFILES_ACTIVE="local", DB_USER="copyright",
               DB_URL="jdbc:postgresql://127.0.0.1:55433/ukcs_identity_test",
               SESSION_ENCRYPTION_KEY=base64.b64encode(secrets.token_bytes(32)).decode(),
               SIGNING_STORE="secrets/local.p12", SIGNING_PASSWORD=signing_password,
               TSA_URL="http://127.0.0.1:8083/", TSA_TRUST_PEM="secrets/tsa/ca.crt",
               STRIPE_SECRET_KEY="unconfigured_" + secrets.token_hex(16),
               STRIPE_WEBHOOK_SECRET="unconfigured_" + secrets.token_hex(16))
    cmd = ["java", "-XX:ActiveProcessorCount=1", "-XX:+UseSerialGC", "-Xmx640m",
           "-XX:TieredStopAtLevel=1", "-jar", str(JAR), "--spring.profiles.active=local",
           "--spring.config.location=classpath:/", "--copyright.stripe.api-base=http://127.0.0.1:1"]
    print("Starting local API", flush=True)
    with tempfile.TemporaryFile() as log:
        process = subprocess.Popen(cmd, cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT)
        try:
            for _ in range(200):
                require(process.poll() is None, "API stopped during startup")
                if b"Started CopyrightServiceApplication in " in os.pread(log.fileno(), 65536, 0):
                    break
                time.sleep(5)
            else:
                raise SystemExit("API readiness timed out")
            print("Local API ready", flush=True)
            IDENTITY["main"]()
        finally:
            if process.poll() is None:
                process.terminate()
                try:
                    process.wait(timeout=60)
                except subprocess.TimeoutExpired:
                    process.kill()
                    process.wait()


def main():
    os.umask(0o077)
    preflight()
    password = next((line.partition("=")[2] for line in (ROOT / ".env").read_text().splitlines()
                     if line.startswith("SIGNING_PASSWORD=")), "")
    require(password, "Local signing fixture password required")
    credentials = {key: secrets.token_hex(16) for key in (
        "DB_PASSWORD", "KC_ADMIN_PASSWORD", "OIDC_CLIENT_SECRET", "AWS_ACCESS_KEY_ID",
        "AWS_SECRET_ACCESS_KEY")}
    env = {key: os.environ[key] for key in ("PATH", "HOME", "XDG_RUNTIME_DIR", "DOCKER_HOST")
           if key in os.environ}
    env.update(credentials)

    def compose(*args):
        return subprocess.check_output(
            ["docker", "compose", "--parallel", "1", "--env-file", "/dev/null", "-p", PROJECT,
             "-f", "docker-compose.yml", "-f", "infra/identity-test.yml", *args],
            cwd=ROOT, env=env, text=True).strip()

    compose("config", "--quiet")
    require(not compose("ps", "-aq"), "Expected an empty test project")
    print("Temporary project", PROJECT, flush=True)
    try:
        for service in ("postgres", "mail", "storage", "buckets", "keycloak"):
            print("Starting", service, flush=True)
            compose("up", "-d", "--no-deps", "--pull", "never", service)
            container = compose("ps", "-aq", service)
            require(container, "Missing test container")
            if service in ("postgres", "storage"):
                target = "/data" if service == "storage" else "/var/lib/postgresql/data"
                mounts = json.loads(subprocess.check_output(
                    ["docker", "inspect", "--format", "{{json .Mounts}}", container], env=env))
                require(any(m["Type"] == "tmpfs" and m["Destination"] == target for m in mounts),
                        "Temporary storage required")
            if service == "postgres":
                for _ in range(60):
                    if subprocess.check_output(["docker", "inspect", "--format",
                        "{{.State.Health.Status}}", container], env=env).strip() == b"healthy":
                        break
                    time.sleep(2)
                else:
                    raise SystemExit("Database startup timed out")
            elif service == "mail":
                ready("http://127.0.0.1:8025/readyz", 90)
            elif service == "storage":
                ready("http://127.0.0.1:9000/health", 150)
            elif service == "buckets":
                require(subprocess.check_output(["docker", "wait", container], timeout=360,
                        env=env).strip() == b"0", "Bucket preparation failed")
            elif service == "keycloak":
                ready(IDENTITY["realm"] + ".well-known/openid-configuration", 1200)
                ready(IDENTITY["realm"] + "protocol/openid-connect/certs", 90)
            print(service, "ready", flush=True)
        application(credentials, password)
    finally:
        compose("down", "--timeout", "45")
        require(not compose("ps", "-aq"), "Test containers still present")
        print("Temporary identity project removed", flush=True)


if __name__ == "__main__":
    try:
        main()
    except (OSError, URLError, ValueError, KeyError, TypeError, subprocess.SubprocessError) as exc:
        sys.exit("Local identity test stopped: " + type(exc).__name__)
