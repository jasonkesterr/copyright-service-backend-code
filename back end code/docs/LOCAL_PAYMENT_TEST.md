# Local payment and evidence acceptance

This exercise uses fictional records, a loopback HTTP payment simulator and the installed Java Stripe SDK. The simulator has no external payment capability. The API must retrieve the authoritative intent, process the inbox, seal the deposit and produce a receipt and certificate. The verifier reads pinned object versions through the local RustFS API independently of the Java application.

## Prerequisites

Use the project root, Linux, a systemd user session, Bash, Java 25, Python 3.11+, curl, OpenSSL, Docker Compose supporting `!override`, and Poppler's `pdfsig` and `pdftotext`. Prepare the local secrets and build the JARs as in the README. Use the local development credentials. No Stripe key is needed. The test assumes all images are cached and the existing `copyright-service_virusdb` volume has already been initialized by the development stack. Signature updates are disabled in this temporary project.

The development stack must be stopped first because the projects use the same loopback ports. Use the dedicated project name below. The test database and object storage use temporary memory-backed mounts and must remain running until the independent verification completes. Do not use a shared or production database, object store or identity realm.

## Repeat the checks

Run these commands in a Bash session at the project root. The Compose commands start one dependency at a time. The active dependencies must stay available to the API during the workflow.

```bash
set -euo pipefail
source scripts/use-java25.sh
umask 077
test -s target/copyright-service-0.0.1-SNAPSHOT.jar
test -s target/copyright-service-0.0.1-SNAPSHOT-keycloak-provider.jar
docker volume inspect copyright-service_virusdb >/dev/null
dc=(docker compose --parallel 1 -p ukcs-payment-test -f docker-compose.yml -f infra/payment-test.yml)
test -z "$(docker compose ps -q)"
test -z "$("${dc[@]}" ps -aq)"
"${dc[@]}" config --quiet
start_fixture() {
  "${dc[@]}" up -d --pull never --no-deps "$1"
}
wait_http() {
  curl -fsS --noproxy '*' --retry-all-errors --retry 240 --retry-delay 4 \
    --max-time 45 --retry-max-time 1200 -o /dev/null "$1"
}
start_fixture postgres
timeout 150 bash -c 'until docker exec ukcs-payment-test-postgres-1 pg_isready -h 127.0.0.1 -U copyright -d ukcs_payment_test; do sleep 3; done'
start_fixture mail
wait_http http://127.0.0.1:8025/readyz
start_fixture storage
wait_http http://127.0.0.1:9000/health
start_fixture buckets
test "$(docker wait ukcs-payment-test-buckets-1)" = 0
start_fixture tsa
sleep 6
test "$(curl -sS --noproxy '*' -o /dev/null -w '%{http_code}' -d '' http://127.0.0.1:8083/)" = 400
start_fixture antivirus
timeout 900 bash -c 'until [ "$(docker inspect --format "{{.State.Health.Status}}" ukcs-payment-test-antivirus-1)" = healthy ]; do sleep 5; done'
start_fixture keycloak
wait_http http://127.0.0.1:8081/realms/copyright/.well-known/openid-configuration
wait_http http://127.0.0.1:8081/realms/copyright/protocol/openid-connect/certs
systemd-run --user --quiet --scope -p CPUQuota=10% -p CPUQuotaPeriodSec=10ms \
  -p MemoryMax=1600M nice -n 18 python3 -B -u scripts/smoke-payment.py
python3 -B scripts/verify-local-evidence.py
```

The first script starts and stops its own Java process. It supplies the local Spring profile to both the application and Modulith and uses an isolated configuration with temporary payment secrets. The second script expects exactly one valid test certificate in this fresh database. Run only once per fresh stack. If a test fails, check the local service statuses and private `local-data/payment-application.log` before teardown. Do not share the raw log.

## Teardown

After the checks, or if a check fails, run the following from the project root. Stopping the temporary data services discards the test database and vault. This command never removes the original development volumes.

```bash
source scripts/use-java25.sh
docker compose --parallel 1 -p ukcs-payment-test -f docker-compose.yml -f infra/payment-test.yml down --timeout 35
```

## Scope

The tests exercise order replay, intent reuse, cancellation, rejection of unauthenticated or stale settlement input, paid order handling, duplicate events, PDF signature integrity and local timestamp verification. The timestamp trust anchor and signing key are development fixtures. This run cannot establish Stripe sandbox delivery, external AWS retention, KMS signing, SES delivery, trusted certificate chains or production policy approval.
