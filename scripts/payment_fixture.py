"""Test-only loopback HTTP peer for the Stripe SDK. No payment data crosses the network."""
from contextlib import contextmanager
import hashlib
import hmac
from http.server import BaseHTTPRequestHandler, HTTPServer
import json
import secrets
import threading
import time
from urllib.parse import parse_qs, urlsplit


class Processor:
    def __init__(self):
        self.key = "local_only_" + secrets.token_hex(24)
        self.signing = secrets.token_hex(32)
        self.intents = {}
        self.orders = {}
        self.reads = {}
        self.rejected = False

    def handle(self, method, path, headers, form):
        if not hmac.compare_digest(headers.get("Authorization", ""), "Bearer " + self.key):
            return 401, {}
        if headers.get("Stripe-Account"):
            return 400, {}
        key = headers.get("Idempotency-Key")
        if method == "POST" and path == "/v1/payment_intents":
            order = form["metadata[orderId]"][0]
            owner = form["metadata[ownerId]"][0]
            amount = int(form["amount"][0])
            if (not order or not owner or key != "order:" + order or amount <= 0 or
                    form["currency"] != ["gbp"] or form["automatic_payment_methods[enabled]"] != ["true"]):
                return 400, {}
            if order in self.orders:
                intent = self.intents[self.orders[order]]
                if intent["metadata"]["ownerId"] != owner or intent["amount"] != amount:
                    return 409, {}
                return 200, intent
            ident = "pi_" + secrets.token_hex(14)
            intent = dict(id=ident, object="payment_intent", status="requires_payment_method",
                          currency="gbp", amount=amount, livemode=False,
                          metadata=dict(orderId=order, ownerId=owner),
                          client_secret=ident + "_secret_" + secrets.token_hex(16))
            self.orders[order] = ident
            self.intents[ident] = intent
            self.reads[ident] = 0
            return 200, intent
        parts = path.strip("/").split("/")
        if len(parts) < 3 or parts[:2] != ["v1", "payment_intents"] or parts[2] not in self.intents:
            return 404, {}
        ident = parts[2]
        intent = self.intents[ident]
        if method == "GET" and len(parts) == 3:
            self.reads[ident] += 1
            return 200, intent
        if method == "POST" and parts[3:] == ["cancel"]:
            if key != "cancel:" + intent["metadata"]["orderId"] or intent["status"] == "succeeded":
                return 400, {}
            intent["status"] = "canceled"
            return 200, intent
        return 404, {}

    def event(self, intent, live=False, age=0):
        now = int(time.time()) - age
        data = dict(id="evt_" + secrets.token_hex(14), object="event", created=now,
                    type="payment_intent.succeeded", livemode=live,
                    data=dict(object=dict(id=intent["id"], object="payment_intent",
                                          metadata=intent["metadata"], status="succeeded")))
        raw = json.dumps(data, separators=(",", ":")).encode()
        signature = hmac.new(self.signing.encode(), str(now).encode() + b"." + raw,
                             hashlib.sha256).hexdigest()
        return raw, f"t={now},v1={signature}"


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def respond(self):
        try:
            size = int(self.headers.get("Content-Length", "0"))
            if not 0 <= size <= 16384:
                raise ValueError("size")
            form = parse_qs(self.rfile.read(size).decode(), max_num_fields=25)
            status, body = self.server.processor.handle(
                self.command, urlsplit(self.path).path, self.headers, form)
        except (ValueError, KeyError, IndexError):
            status, body = 400, {}
        if status != 200:
            self.server.processor.rejected = True
            body = {"error": {"type": "invalid_request_error", "message": "Fixture contract error"}}
        payload = json.dumps(body).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(payload)))
        self.end_headers()
        self.wfile.write(payload)

    do_POST = do_GET = respond


@contextmanager
def loopback_processor():
    with HTTPServer(("127.0.0.1", 0), Handler) as http:
        http.processor = Processor()
        server = threading.Thread(target=http.serve_forever, daemon=True)
        server.start()
        try:
            yield http.processor, "http://127.0.0.1:" + str(http.server_port)
        finally:
            http.shutdown()
            server.join()
