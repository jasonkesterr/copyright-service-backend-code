"""Sequential development checks against loopback only. Leaves one fictional account and draft."""
import hashlib
import http.cookiejar
import json
import re
import secrets
import time
import urllib.error
import urllib.request as client
import uuid
from urllib.parse import urlsplit

API = "http://127.0.0.1:8080/api/v1"
MAIL = "http://127.0.0.1:8025/api/v1"


class NoRedirect(client.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


def require(condition, message):
    if not condition:
        raise SystemExit(message)


# Never send browser credentials, proxy settings or a redirect to an upload or mail endpoint.
cookies = http.cookiejar.CookieJar()
browser = client.build_opener(client.ProxyHandler({}), NoRedirect(), client.HTTPCookieProcessor(cookies))
isolated = client.build_opener(client.ProxyHandler({}), NoRedirect())


def csrf_token():
    return next((c.value for c in cookies if c.name == "XSRF-TOKEN"), None)


def call(path, body=None, *, expect=200, key=None, csrf=True):
    headers = {"Accept": "application/json", "X-Request-ID": str(uuid.uuid4())}
    payload = None
    if body is not None:
        payload = json.dumps(body).encode()
        headers["Content-Type"] = "application/json"
        headers["Idempotency-Key"] = key or str(uuid.uuid4())
        if csrf and csrf_token():
            headers["X-XSRF-TOKEN"] = csrf_token()
    req = client.Request(API + path, payload, headers)
    try:
        response = browser.open(req, timeout=25)
    except urllib.error.HTTPError as error:
        response = error
    with response:
        status = response.status
        print(req.get_method(), re.sub(r"[A-Za-z0-9_-]{24,}", "[id]", path), status, flush=True)
        require(status == expect, f"Expected HTTP {expect} at {path}")
        require(response.headers.get("X-Request-ID") == headers["X-Request-ID"],
                f"Missing or incorrect request ID at {path}")
        raw = response.read()
        if status == 204:
            require(not raw, f"Unexpected body at {path}")
            return None
        result = json.loads(raw)
        if status >= 400:
            require(result["error"]["requestId"] == headers["X-Request-ID"], "Error ID mismatch")
        return result


def receive(email, subject):
    for _ in range(15):
        with isolated.open(MAIL + "/messages", timeout=5) as response:
            messages = json.load(response)["messages"]
        for message in messages:
            if message["Subject"] != subject or not any(
                    entry["Address"] == email for entry in message["To"]):
                continue
            with isolated.open(MAIL + "/message/" + message["ID"], timeout=5) as response:
                content = json.load(response)["Text"]
            match = re.search(r"(?m)^([a-zA-Z0-9_-]{43})\s*$", content)
            require(match is not None, "Local verification message did not contain a code")
            return match.group(1)
        time.sleep(1)
    raise SystemExit("Local mail did not arrive")


def send_part(part, content):
    url = part["presignedUrl"]
    parsed = urlsplit(url)
    require((parsed.scheme, parsed.netloc) == ("http", "127.0.0.1:9000"), "Unexpected storage origin")
    headers = part.get("requiredHeaders") or {}
    require(not {"authorization", "cookie", "host", "proxy-authorization"}.intersection(
        name.lower() for name in headers), "Unexpected signed header")
    request = client.Request(url, content, headers, method="PUT")
    try:
        with isolated.open(request, timeout=25) as response:
            require(response.status == 200 and response.headers.get("ETag"), "Missing part ETag")
            print("S3 UploadPart", response.status)
            return response.headers["ETag"]
    except urllib.error.URLError:
        raise SystemExit("Local storage rejected or could not receive the part") from None


def prepare_draft():
    email = secrets.token_hex(12) + "@example.test"
    password = secrets.token_urlsafe(32)
    address = dict(line1="17 Test Lane", city="London", countryCode="GB", postalCode="SW1A 1AA")
    call("/auth/register", dict(email=email, password=password, name="Local Author",
                                address=address), expect=201)
    code = receive(email, "Verify your email")
    call("/auth/verify-email", dict(token=code), expect=204)
    call("/auth/verify-email", dict(token=code), expect=410)
    login = call("/auth/login", dict(email=email, password=password))
    require(login["status"] == "AUTHENTICATED", "Unexpected authentication state")
    profile = call("/account/profile")
    require(profile["email"] == email and profile["shippingAddress"]["city"] == "London",
            "Profile or initial address mismatch")
    require(csrf_token(), "CSRF cookie missing after profile retrieval")
    draft = dict(title="Local integration", category="LITERARY", creationDate="2025-03-20",
                 authors=[dict(fullName="Local Author", role="author", country="GB",
                               isPrimaryClaimant=True)])
    call("/registrations", draft, csrf=False, expect=403)
    draft_key = str(uuid.uuid4())
    created = call("/registrations", draft, expect=201, key=draft_key)
    replay = call("/registrations", draft, expect=201, key=draft_key)
    require(replay == created, "Draft replay returned a different resource")
    data = b"Copyright Service local verification"
    upload = call("/uploads/multipart/init", dict(
        targetType="REGISTRATION_VERSION", targetId=created["versionId"], fileName="original.txt",
        mimeType="text/plain", byteSize=len(data), clientSha256=hashlib.sha256(data).hexdigest()),
        expect=201)
    part = upload["parts"][0]
    tag = send_part(part, data)
    url = "/uploads/multipart/" + upload["uploadId"]
    call(url + "/complete", {"etags": [{"partNumber": part["partNumber"], "etag": tag}]})
    for _ in range(15):
        time.sleep(1)
        status = call(url)["status"]
        require(status != "QUARANTINED", "The local deposit failed screening")
        if status == "CLEAN":
            break
    else:
        raise SystemExit("Scan did not complete")
    items = [dict(
        itemType="NEW_REGISTRATION", registrationId=created["id"],
        versionId=created["versionId"], termYears=5, quantity=1)]
    quote = call("/checkout/quote", {"items": items})
    require(quote["totalPence"] == 6000 and quote["currency"] == "GBP", "Incorrect quote")
    return profile, items, quote


def main():
    profile, _, _ = prepare_draft()
    refresh_key = str(uuid.uuid4())
    refresh = call("/auth/session/refresh", {}, key=refresh_key)
    require(call("/auth/session/refresh", {}, key=refresh_key) == refresh, "Refresh replay mismatch")
    require(call("/account/profile")["accountId"] == profile["accountId"], "Session owner changed")
    call("/auth/logout", {}, expect=204)
    call("/account/profile", expect=401)
    print("Sequential browser checks passed. No order or payment was submitted.")


if __name__ == "__main__":
    main()
