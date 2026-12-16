"""Exercise an ephemeral fictional identity on the local development stack only."""
import base64
import hashlib
import hmac
import http.cookiejar
import json
from pathlib import Path
import runpy
import secrets
import struct
import time
import uuid
from urllib.error import HTTPError, URLError
from urllib.parse import parse_qs, urlencode, urljoin, urlsplit
from urllib.request import HTTPCookieProcessor, ProxyHandler, Request, build_opener

from bs4 import BeautifulSoup

smoke = runpy.run_path(str(Path(__file__).with_name("smoke-local.py")))
call, require, receive = (smoke[k] for k in ("call", "require", "receive"))
browser, isolated, api = (smoke[k] for k in ("browser", "isolated", "API"))
realm = "http://127.0.0.1:8081/realms/copyright/"
callback = api + "/auth/oidc/callback"


class LocalRealmPolicy(http.cookiejar.DefaultCookiePolicy):
    # Keycloak issues Secure cookies on loopback. Confine the exception to the
    # dedicated realm client, which cannot redirect or reach any other origin.
    def return_ok_secure(self, cookie, request):
        return request.full_url.startswith(realm) and cookie.domain == "127.0.0.1"


hosted = build_opener(ProxyHandler({}), smoke["NoRedirect"](),
                      HTTPCookieProcessor(http.cookiejar.CookieJar(LocalRealmPolicy())))


def page(url, data=None):
    parts = urlsplit(url)
    is_provider = url.startswith(realm) and parts.netloc == "127.0.0.1:8081"
    require(is_provider or (data is None and url.split("?")[0] in
            (api + "/auth/oidc/start", callback)), "Unexpected login destination")
    req = Request(url, None if data is None else urlencode(data).encode())
    try:
        response = (hosted if is_provider else browser).open(req, timeout=60)
    except HTTPError as exc:
        response = exc
    with response:
        status = response.status
        print("Hosted identity", parts.path, status, flush=True)
        require(status in (200, 302, 303), "Unexpected hosted login status")
        if status != 200:
            return urljoin(url, response.headers["Location"]), None
        return url, BeautifulSoup(response.read(), "html.parser")


def otp(seed):
    # The development realm uses six digits with a 30-second interval.
    if time.time() % 30 > 22:
        time.sleep(31 - time.time() % 30)
    key = base64.b32decode(seed + "=" * (-len(seed) % 8), casefold=True)
    mac = hmac.digest(key, struct.pack(">Q", int(time.time()) // 30), hashlib.sha1)
    start = mac[-1] & 15
    return f"{(int.from_bytes(mac[start:start+4], 'big') & 0x7fffffff) % 1000000:06d}"


def enrol(email, password):
    url, _ = page(api + "/auth/oidc/start")
    params = parse_qs(urlsplit(url).query)
    require(url.startswith(realm) and params.get("redirect_uri") == [callback] and
            params.get("code_challenge_method") == ["S256"], "Unexpected OIDC request")
    url += "&kc_action=CONFIGURE_TOTP"
    data = seed = None
    manual = False
    for _ in range(14):
        is_callback = url.split("?")[0] == callback
        url, html = page(url, data)
        data = None
        if is_callback:
            require(url == "http://127.0.0.1:8080/" and seed, "Missing OIDC completion")
            return seed
        if html is None:
            continue
        form = html.select_one("form[method=post]")
        require(form is not None, "No hosted identity form found")
        url = urljoin(url, form["action"])
        require(url.startswith(realm + "login-actions/"), "Unexpected identity form action")
        data = {i["name"]: i.get("value", "") for i in form.select("input[type=hidden][name]")}
        names = {i["name"] for i in form.select("input[name]")}
        if "password" in names:
            data.update(username=email, password=password)
        elif "totpSecret" in names and "totp" in names:
            require(seed is None, "Local authenticator enrolment was rejected")
            # The hidden value is Keycloak's form state. Use the Base32 key
            # presented to an authenticator on the manual setup screen.
            secret = html.select_one("#kc-totp-secret-key")
            if not secret:
                link = html.select_one('a[href*="mode=manual"]')
                require(link and not manual, "No manual setup link available")
                manual = True
                url = urljoin(url, link["href"])
                data = None
                continue
            seed = "".join(secret.get_text().split())
            data.update(totp=otp(seed), userLabel="Local integration")
        elif "lastName" in names:
            data.update(firstName="Local", lastName="Writer", email=email)
        else:
            raise SystemExit("Unrecognised hosted identity form")
    raise SystemExit("Too many hosted login steps")


def session_cookie():
    session = next((c for c in smoke["cookies"] if c.name == "SESSION"), None)
    require(session and session.has_nonstandard_attr("HttpOnly"), "HTTP-only session required")
    return session.value


def reject_old_cookie(value):
    request = Request(api + "/account/profile", headers={"Cookie": "SESSION=" + value})
    try:
        with isolated.open(request, timeout=25):
            raise SystemExit("A retired browser session still works")
    except HTTPError as exc:
        with exc:
            require(exc.code == 401, "Unexpected response for a retired browser session")
    print("Retired session rejected", flush=True)


def refresh(account_id):
    before = session_cookie()
    call("/auth/session/refresh", {}, csrf=False, expect=403)
    key = str(uuid.uuid4())
    result = call("/auth/session/refresh", {}, key=key)
    require(set(result) == {"expiresAt"} and result["expiresAt"], "Invalid refresh response")
    after = session_cookie()
    require(after != before, "Session did not rotate")
    reject_old_cookie(before)
    require(call("/auth/session/refresh", {}, key=key) == result and session_cookie() == after,
            "Refresh retry changed the result or rotated the session again")
    require(call("/account/profile")["accountId"] == account_id, "Refresh changed identity")


def logout():
    old = session_cookie()
    call("/auth/logout", {}, expect=204)
    call("/account/profile", expect=401)
    reject_old_cookie(old)


def main():
    email = secrets.token_hex(12) + "@example.test"
    original = secrets.token_urlsafe(32)
    credentials = dict(email=email, password=original)
    registration = call("/auth/register", dict(**credentials, name="Local Writer"), expect=201)
    require(registration["status"] == "PENDING_VERIFICATION", "Verification required")
    call("/auth/login", credentials, expect=401)
    verify = dict(token=receive(email, "Verify your email"))
    call("/auth/verify-email", verify, expect=204)
    call("/auth/verify-email", verify, expect=410)
    require(call("/auth/login", credentials) == {"status": "AUTHENTICATED"},
            "Unexpected password sign-in response")
    denial = call("/account/privacy/exports", {}, expect=403)
    require(denial["error"]["code"] == "STEP_UP_REQUIRED", "Password-only step-up check failed")
    refresh(registration["accountId"])
    logout()
    unknown = call("/auth/password-reset/request",
                   dict(email=secrets.token_hex(12) + "@example.test"), expect=202)
    known = call("/auth/password-reset/request", dict(email=email), expect=202)
    require(known == unknown == {"accepted": True}, "Recovery response disclosed account status")
    password = secrets.token_urlsafe(32)
    reset = dict(token=receive(email, "Reset your password"), newPassword=password)
    call("/auth/password-reset/confirm", reset, expect=204)
    call("/auth/password-reset/confirm", reset, expect=410)
    call("/auth/login", credentials, expect=401)
    call("/auth/oidc/start?returnTo=%2Fnot-allowed", expect=400)
    call("/auth/oidc/callback?code=unused&state=invalid", expect=400)
    verify_mfa(email, password, registration)


def challenge(email, password):
    login = call("/auth/login", dict(email=email, password=password))
    require(set(login) == {"status", "expiresIn", "challengeId"} and login["challengeId"]
            and login["status"] == "MFA_REQUIRED" and login["expiresIn"] == 120,
            "Unexpected two-step challenge")
    call("/account/profile", expect=401)
    return login["challengeId"]


def verify_mfa(email, password, registration):
    seed = enrol(email, password)
    require(call("/account/profile")["accountId"] == registration["accountId"], "OIDC subject mismatch")
    logout()
    stale = challenge(email, password)
    print("Waiting for the 120-second MFA challenge to expire", flush=True)
    time.sleep(123)
    call("/auth/mfa/verify", dict(challengeId=stale, otp=otp(seed)), expect=410)
    call("/account/profile", expect=401)
    failed = challenge(email, password)
    require(failed != stale, "MFA challenge reused")
    call("/auth/mfa/verify", dict(challengeId=failed, otp="short"), expect=400)
    # Eight digits pass the API shape check but cannot be the six-digit realm code.
    call("/auth/mfa/verify", dict(challengeId=failed, otp="12345678"), expect=401)
    call("/auth/mfa/verify", dict(challengeId=failed, otp=otp(seed)), expect=410)
    call("/account/profile", expect=401)
    fresh = challenge(email, password)
    require(fresh not in (stale, failed), "Repeated challenge")
    answer = dict(challengeId=fresh, otp=otp(seed))
    result = call("/auth/mfa/verify", answer)
    require(result == {"status": "AUTHENTICATED"}, "Unexpected MFA authentication response")
    call("/auth/mfa/verify", answer, expect=410)
    require(call("/account/profile")["accountId"] == registration["accountId"], "MFA subject mismatch")
    export = call("/account/privacy/exports", {}, expect=202)
    for _ in range(28):
        time.sleep(1)
        export = call("/account/privacy/exports/" + export["requestId"])
        if export["status"] == "READY":
            break
    require(export["status"] == "READY", "Local profile export did not complete")
    url = export["downloadUrl"]
    require(url.startswith("http://127.0.0.1:9000/"), "Unexpected export origin")
    with isolated.open(url, timeout=25) as r:
        require(json.load(r)["email"] == email, "Incorrect export owner")
    refresh(registration["accountId"])
    logout()
    print("Local verification, recovery, OIDC, MFA, expiry, step-up, refresh and logout passed.")


if __name__ == "__main__":
    try:
        main()
    except (URLError, OSError, ValueError, KeyError, TypeError) as exc:
        raise SystemExit("Local identity check failed: " + type(exc).__name__) from None
