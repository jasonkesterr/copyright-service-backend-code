# Keycloak authentication and MFA acceptance

**Passed locally on 15 December 2026.** The test used the application and provider JARs listed in [the verification record](../VERIFICATION.md). Keycloak 26.8.2 ran the packaged compatibility provider and imported the development realm. A generated fictional identity completed the workflow against the Spring API. The test used a real time-based one-time password (TOTP) enrolment and the system clock.

## Observed results

| Stage | Result |
| --- | --- |
| Register and verify | Registration returned 201 and PENDING_VERIFICATION. Login before verification returned 401. The code received through local Mailpit produced 204 once and 410 on replay. |
| Password login | Login returned 200 and AUTHENTICATED. The password-only session received 403 STEP_UP_REQUIRED for a privacy export. |
| Recovery | Both known and unknown addresses received the same 202 acknowledgement. The Mailpit reset code returned 204 once and 410 on replay. The former password returned 401. |
| Hosted OIDC | An unapproved return path and invalid callback state each returned 400. The hosted flow requested S256 PKCE and the expected callback, completed manual TOTP enrolment and returned to the correct account. |
| MFA pending | Password submission after enrolment returned MFA_REQUIRED with a distinct challenge ID and a 120-second lifetime. Profile access returned 401 before verification. |
| Expiry | After a 123-second wait the first challenge returned 410 with a current authenticator code. Profile access remained blocked. |
| Invalid responses | A malformed OTP returned 400. An eight-digit value accepted by the API format check but invalid for the six-digit test realm returned 401. Retrying that consumed challenge with the current code returned 410. |
| MFA success | A fresh challenge with a valid code returned 200 and AUTHENTICATED. Replaying that challenge returned 410. The profile matched the enrolled account. |
| Protected action | The export request returned 202, reached READY and produced a local signed download containing the expected test email. |
| Session renewal | Both password and MFA sessions rejected refresh without CSRF (403). Correct refresh rotated the HTTP-only session cookie. Retrying the same idempotency key preserved the expiry and new cookie. Profile access remained bound to the same account. |
| Logout | Password, hosted and MFA sessions each returned 204 at logout and 401 on the next profile request. An independent client received 401 for all five retired cookies from two renewals and three logouts. |

The successful run logged 49 API requests, eight hosted sign-in steps and five independent retired-cookie checks. Mailbox polling, schema setup, readiness checks and the signed export download are outside those counts. Polling counts may vary.

## Repeat locally

Use a local Docker Unix socket, Linux with a systemd user session, Compose supporting `!override`, Java 25, Python 3.11+ and Beautiful Soup 4. Prepare the local development signing fixtures and build both JARs as described in the [README](../README.md). The runner uses the local signing store password solely to start the local API. It generates transient credentials for this run. Keep the regular development stack stopped. The runner checks that loopback ports 55433, 1025, 8025, 8080, 8081, 9000, 9001 and 9081 are free.

The PostgreSQL, Mailpit, RustFS, AWS CLI and Keycloak images specified in docker-compose.yml must already be cached. Compose uses `--pull never`. The local AWS CLI prepares buckets on RustFS. The runner does not start payments, the timestamp service or antivirus.

From the project root run the following in Bash.

```bash
source scripts/use-java25.sh
umask 077
systemd-run --user --quiet --scope -p CPUQuota=10% -p CPUQuotaPeriodSec=10ms \
  -p MemoryMax=1600M nice -n 18 python3 -B -u scripts/test-identity-local.py
```

The [runner](../scripts/test-identity-local.py) starts one dependency at a time and waits for readiness. Each container has its own 0.1 CPU limit in the [Compose override](../infra/identity-test.yml). The Java application shares the runner's systemd limit. The [workflow](../scripts/smoke-identity.py) runs sequentially using HTTP cookie jars. The hosted client permits Keycloak's Secure cookies only on its loopback realm. It does not print actual verification codes, tokens, cookies, OTP secrets or signed download URLs.

PostgreSQL and RustFS store test data in memory-backed mounts. Keycloak and Mailpit use disposable containers. The runner normally stops the API and removes only its randomly named Compose project on exit. If the host stops unexpectedly, check for leftover projects with `docker compose ls -a` and match the exact generated project name printed at startup before cleanup. No existing development volumes need to be removed.

## Limits

The exercise covered a local development realm, the default authenticator and HTTP protocol behaviour. Production client and realm settings, TLS and browser cookie enforcement, live mail delivery, recovery of a lost authenticator, cross-device single sign-out, and production claim mappings remain unverified. The step-up export was checked before MFA session refresh. The post-refresh check verified account access only. This run does not establish a production MFA policy or prove that all logins require MFA.
