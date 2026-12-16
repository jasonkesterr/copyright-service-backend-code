"""Offline payment and evidence acceptance for the disposable ukcs-payment-test project."""
from contextlib import contextmanager
import json
import os
from pathlib import Path
import runpy
import socket
import subprocess
import tempfile
import time
from urllib.error import HTTPError
from urllib.request import Request
import uuid

from payment_fixture import loopback_processor

root = Path(__file__).resolve().parents[1]
smoke = runpy.run_path(str(root / "scripts/smoke-local.py"))
call, require, api = (smoke[k] for k in ("call", "require", "API"))
project = "ukcs-payment-test-"


def database(query):
    return subprocess.check_output(
        ["docker", "exec", project + "postgres-1", "psql", "-XAt", "-v", "ON_ERROR_STOP=1",
         "-U", "copyright", "-d", "ukcs_payment_test", "-c", query], text=True).strip()


def guard():
    for service, target, public, inside in (("postgres", "/var/lib/postgresql/data", 55432, 5432),
                                            ("storage", "/data", 9000, 9000)):
        name = project + service + "-1"
        result = subprocess.check_output(["docker", "inspect", "--format",
                                          "{{json .Mounts}}", name], text=True)
        require(any(m["Type"] == "tmpfs" and m["Destination"] == target
                    for m in json.loads(result)), "Temporary data mount required")
        address = subprocess.check_output(["docker", "port", name, str(inside)], text=True).strip()
        require(address == "127.0.0.1:" + str(public), "Isolated loopback port required")
    for port in (8080, 9081):
        with socket.socket() as s:
            require(s.connect_ex(("127.0.0.1", port)) != 0, "Stop other local applications first")
    require(database("select current_database()") == "ukcs_payment_test", "Wrong database")


@contextmanager
def application(peer, base):
    # Do not source shell code or inherit provider secrets, proxies or Spring overrides.
    values = dict(line.split("=", 1) for line in (root / ".env").read_text().splitlines()
                  if "=" in line and not line.startswith("#"))
    env = {key: values[key] for key in (
        "DB_PASSWORD", "OIDC_CLIENT_SECRET", "SESSION_ENCRYPTION_KEY", "SIGNING_PASSWORD",
        "AWS_ACCESS_KEY_ID", "AWS_SECRET_ACCESS_KEY")}
    env.update(PATH=os.environ["PATH"], SPRING_PROFILES_ACTIVE="local", DB_USER="copyright", AWS_REGION="eu-west-2",
               AWS_EC2_METADATA_DISABLED="true", SIGNING_STORE="secrets/local.p12",
               TSA_URL="http://127.0.0.1:8083/", TSA_TRUST_PEM="secrets/tsa/ca.crt",
               STRIPE_SECRET_KEY=peer.key, STRIPE_WEBHOOK_SECRET=peer.signing,
               DB_URL="jdbc:postgresql://127.0.0.1:55432/ukcs_payment_test")
    cmd = ["java", "-XX:ActiveProcessorCount=1", "-XX:+UseSerialGC", "-Xmx640m",
           "-XX:TieredStopAtLevel=1", "-jar", "target/copyright-service-0.0.1-SNAPSHOT.jar",
           "--spring.profiles.active=local", "--spring.config.location=classpath:/",
           "--copyright.stripe.api-base=" + base, "--copyright.stripe.live=false"]
    (root / "local-data").mkdir(exist_ok=True)
    with (root / "local-data/payment-application.log").open("w+") as log:
        os.fchmod(log.fileno(), 0o600)
        process = subprocess.Popen(cmd, cwd=root, env=env, stdout=log, stderr=subprocess.STDOUT)
        try:
            for _ in range(190):
                require(process.poll() is None, "Test application stopped during startup")
                if "Started CopyrightServiceApplication in " in Path(log.name).read_text():
                    break
                time.sleep(5)
            else:
                raise SystemExit("Application readiness timeout")
            print("Temporary application ready with local payment transport", flush=True)
            yield
        finally:
            if process.poll() is None:
                process.terminate()
                try:
                    process.wait(timeout=45)
                except subprocess.TimeoutExpired:
                    process.kill()
                    process.wait()


def webhook(raw, signature, expected=200):
    request = Request(api + "/webhooks/payment", raw, {
        "Content-Type": "application/json", "Stripe-Signature": signature})
    try:
        result = smoke["isolated"].open(request, timeout=40)
    except HTTPError as error:
        result = error
    with result:
        require(result.status == expected, f"Unexpected webhook response {result.status}")
        if expected == 200:
            require(json.load(result)["received"] is True, "Missing acknowledgement")
        print("Webhook", result.status, flush=True)


def wait_for(query, expected, timeout=120):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        actual = database(query)
        if actual == expected:
            return
        time.sleep(3)
    raise SystemExit(f"Worker check timed out, expected {expected}, found {actual}")


def order(peer, profile, items, quote):
    body = dict(items=items, quoteId=quote["quoteId"], declarationAccepted=True,
                declarationVersion="local-v1")
    key = str(uuid.uuid4())
    first = call("/orders", body, expect=201, key=key)
    require(call("/orders", body, expect=201, key=key) == first, "Order replay mismatch")
    require(first["totalPence"] == 6000 and first["status"] == "PENDING_PAYMENT",
            "Incorrect new order")
    oid = str(uuid.UUID(first["orderId"]))
    path = "/orders/" + oid
    payment = call(path + "/payment/retry", {})
    again = call(path + "/payment/retry", {})
    intent = peer.intents[peer.orders[oid]]
    require(payment["paymentIntentClientSecret"] == intent["client_secret"] ==
            again["paymentIntentClientSecret"], "Payment retry created a new intent")
    require(intent["metadata"]["ownerId"] == profile["accountId"] and
            intent["amount"] == first["totalPence"], "Payment binding mismatch")
    return path, intent


def document(path):
    with smoke["browser"].open(api + path, timeout=60) as response:
        require(response.headers.get_content_type() == "application/pdf", "Unexpected PDF type")
        data = response.read()
        require(data.startswith(b"%PDF-"), "Invalid document")
        return data


def check_documents(path, registration):
    receipt = document(path + "/receipt")
    text = subprocess.check_output(["pdftotext", "-", "-"], input=receipt)
    require(b"Total: GBP 60.00" in text, "Receipt total differs from quote")
    detail = call(registration)
    require(detail["status"] == "ACTIVE" and len(detail["certificates"]) == 1,
            "Expected one active registration and one certificate")
    version = detail["versions"][0]
    require(version["status"] == "SEALED" and version["files"][0]["status"] == "SEALED",
            "Deposit was not sealed")
    require(len(version["manifestSha256"]) == 64 and len(version["manifestSha512"]) == 128
            and version["timestampTokenRef"], "Missing manifest or timestamp")
    cert = document(registration + "/certificate")
    with tempfile.TemporaryDirectory() as directory:
        filename = Path(directory) / "fixture.pdf"
        filename.write_bytes(cert)
        result = subprocess.check_output(["pdfsig", "-nocert", str(filename)],
                                         env=dict(os.environ, LC_ALL="C"))
        require(b"Signature is Valid" in result, "PDF signature verification failed")
    code = detail["certificates"][0]["certificateCode"]
    with smoke["isolated"].open(api + "/public/verify/" + code, timeout=30) as response:
        public = json.load(response)
    require(public["valid"] and public["manifestSha256"] == version["manifestSha256"]
            and not set(public).intersection({"files", "storageKey", "email", "ownerId"}),
            "Public certificate result mismatch")


def exercise(peer):
    profile, items, quote = smoke["prepare_draft"]()
    registration = "/registrations/" + items[0]["registrationId"]
    cancelled, previous = order(peer, profile, items, quote)
    call(cancelled + "/cancel", {"reason": "Local test cancellation"})
    require(previous["status"] == "canceled" and call(cancelled)["status"] == "CANCELLED"
            and call(registration)["status"] == "DRAFT", "Cancellation did not unfreeze draft")
    call(cancelled + "/payment/retry", {}, expect=409)
    quote = call("/checkout/quote", {"items": items})
    path, intent = order(peer, profile, items, quote)
    require(len(peer.intents) == 2, "Unexpected extra PaymentIntent")
    call(path + "/receipt", expect=409)
    raw, signed = peer.event(intent)
    webhook(raw + b" ", signed, 400)
    webhook(*peer.event(intent, live=True), 400)
    webhook(*peer.event(intent, age=600), 400)
    require(database("select count(*) from payment.payment_webhook_inbox") == "0", "Invalid event persisted")
    reads = peer.reads[intent["id"]]
    webhook(raw, signed)
    processed = "select count(*) from payment.payment_webhook_inbox where status='PROCESSED'"
    wait_for(processed, "1")
    require(peer.reads[intent["id"]] > reads and call(path)["status"] == "PENDING_PAYMENT",
            "Early webhook incorrectly caused settlement")
    print("Unconfirmed provider state prevented settlement", flush=True)
    intent["status"] = "succeeded"
    raw, signed = peer.event(intent)
    webhook(raw, signed)
    webhook(raw, signed)
    webhook(*peer.event(intent))
    wait_for(processed, "3")
    wait_for("select count(*) from orders.customer_order where status='COMPLETED'", "1", 210)
    require(database("select count(*) from payment.payment_webhook_inbox") == "3", "Repeated event stored")
    for action in ("PAYMENT_SETTLED", "CERTIFICATE_ISSUED"):
        require(database("select count(*) from audit.audit_event where action='" + action + "'") == "1",
                "Repeated or missing " + action)
    require(call(path)["paymentStatus"] == "PAID", "Order not marked as paid")
    call(path + "/cancel", {"reason": "Settlement race test"}, expect=409)
    require(not call(path + "/payment/retry", {}).get("paymentIntentClientSecret"),
            "Already paid order exposed a payment secret")
    check_documents(path, registration)
    require(not peer.rejected, "Unexpected Stripe SDK request")
    call("/auth/logout", {}, expect=204)
    print("LOCAL PASS: cancellation, replay, authoritative settlement, receipt, sealed evidence,"
          " signed certificate and public verification. No external payment.", flush=True)


if __name__ == "__main__":
    try:
        guard()
        with loopback_processor() as (peer, base), application(peer, base):
            exercise(peer)
    except (OSError, ValueError, KeyError, subprocess.CalledProcessError) as exc:
        raise SystemExit("Local payment test failed: " + type(exc).__name__) from None
