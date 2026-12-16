# Copyrights UK REST API Service

Single Spring Boot application in `com.copyrightsuk.copyright`. Maven coordinates are `com.copyrightsuk:copyright-service:0.0.1-SNAPSHOT`. The application requires Java 25, Spring Boot 4.2.0, Spring Modulith 2.2.0 and PostgreSQL. The frontend is a separate project. No deployment is performed.

## Verification status

The 15 December 2026 PostgreSQL branch build passed all 47 tests and Spring Modulith verification. JaCoCo measured 91.39% line and 81.25% branch coverage. See [the verification record](VERIFICATION.md) for the test scope, artifact checksums and outstanding provider acceptance work.

## PostgreSQL model

**Use a fresh database for this branch.** The 14 module histories replace the legacy public-schema baseline. The supplied Compose file selects new named volumes and enables prepared transactions. Keep the original data and any existing object store separate. Do not run the combined standalone scripts on a Flyway-managed installation.

Start with the [database design and API crosswalk](DATABASE_DESIGN.md), [editable ERD](DATABASE_ERD.drawio), [PNG](DATABASE_ERD.png) and [column dictionary](DATA_DICTIONARY.csv). The [migration strategy](DATABASE_MIGRATION_STRATEGY.md) explains per-module database configuration and the optional private audit process. The [backup runbook](DATABASE_BACKUP_RECOVERY.md) covers restore drills and unresolved transaction decisions.

For non-local profiles provision the owner and application roles separately, supply each module login and set a unique XA node plus durable journal. PostgreSQL must support prepared transactions. The default application process hosts all modules and the REST API.

## Run on a stable workstation

Use Git, Bash, Java 25, Docker Compose, Python 3 and OpenSSL. Set `COPYRIGHT_JAVA_HOME` to your JDK 25 directory before sourcing the environment script if it is outside `~/.local/share/copyright-toolchain/jdk-25`. Skip the clone and directory change if you are already in the project root.

```bash
git clone --branch codex/integrated-web-application https://github.com/jasonkesterr/copyright-service-backend-code.git
cd copyright-service-backend-code
cd 'back end code'
source scripts/use-java25.sh
java -version
docker info
./scripts/setup-local.sh
./mvnw -B -ntp -DskipTests package
docker compose --parallel 1 up -d
docker compose ps -a
./scripts/run-local.sh
```

If both verified JARs are already present in target, skip the package step. Compose starts containers in sequence with this command. The services must then run together for the full development workflow. The package step builds the provider before Compose mounts it. This is a development startup procedure. Run the full verification below separately. Allow Keycloak to complete realm import and ClamAV to load its definitions. The buckets container should finish with exit code 0. Use `docker compose logs --tail 30 keycloak antivirus buckets` to diagnose startup. After a provider rebuild, recreate Keycloak with `docker compose up -d --force-recreate --no-deps keycloak`. Development Keycloak uses disposable storage. PostgreSQL and object volumes persist across `docker compose down`. Keep the same `.env` with these volumes. Stop the application with Ctrl+C before cleaning the Maven target directory.

| Loopback service | Port or URL |
| --- | --- |
| API | http://127.0.0.1:8080/api/v1 |
| Swagger UI | http://127.0.0.1:8080/swagger-ui/index.html |
| OpenAPI | http://127.0.0.1:8080/openapi.json |
| Keycloak | http://127.0.0.1:8081/realms/copyright |
| Mailpit | http://127.0.0.1:8025 |
| SMTP, PostgreSQL, ClamAV | 1025, 5432, 3310 |
| RustFS S3 and console | 9000, 9001 |
| Development RFC 3161 authority | 8083 |
| Actuator | 9081, requires MONITORING |

From a second terminal in this directory run `python3 scripts/smoke-local.py`. It uses a fictional email, reads the verification message from Mailpit, signs in, creates a draft, uploads a short generated text over a presigned URL, polls screening, checks the GBP quote and exercises refresh and logout. It leaves a local account and draft. No card or live Stripe operation is involved. Do not supply real deposits or personal details to the development stack.

### Local identity acceptance

For an isolated run with automatic cleanup, use [Keycloak authentication and MFA testing](docs/LOCAL_KEYCLOAK_TEST.md) with the ordinary development stack stopped. The runner starts one service at a time and checks actual challenge expiry, recovery, session rotation and protected access with the packaged Keycloak provider.

For a run against an existing local development stack, use the steps below.

After the registration check completes, run `python3 -B scripts/smoke-identity.py` with Beautiful Soup 4 installed in the Python environment. This creates a separate fictional development identity, uses the Mailpit reset flow, completes hosted OIDC and enrols an authenticator. It then checks the two-stage challenge, replay rejection, a profile export and logout. The credentials and OTP seed exist only in the test process and Keycloak. The development profile and export remain in local storage.

The test uses a dedicated cookie jar for Keycloak's Secure cookies on HTTP loopback, restricted to the development realm on 127.0.0.1:8081. It manually follows only local identity steps. Do not point it at a remote environment. After the workflows, stop the API and then use `docker compose --parallel 1 stop` to retain the development volumes.

### Offline payment and evidence testing

The [local payment test](docs/LOCAL_PAYMENT_TEST.md) runs the packaged application with the Java Stripe SDK connected to a loopback simulator. It uses separate temporary PostgreSQL and RustFS mounts, verifies signed webhooks, checks the receipt and certificate, and independently verifies stored evidence and its timestamp. Stop the ordinary development stack before this test. No Stripe credentials are used.

### Certificate validation

The [offline certificate checks](docs/LOCAL_CERTIFICATE_VALIDATION.md) exercise PDF signing and RFC 3161 validation with temporary CAs, signed revocation lists and loopback services. Production requires separate trust and revocation settings. Supply `SIGNING_TRUST_PEM`, `SIGNING_CRL_PEM` and `TSA_CRL_PEM` alongside the signing chain and approved TSA roots. Read the rotation instructions before enabling production.

### Local AWS testing

The [offline AWS checks](docs/LOCAL_AWS_TESTS.md) exercise S3 version pinning, Object Lock, encryption request headers, KMS PDF signing and SES delivery failure handling using generated test credentials and local endpoints. They run without the development Compose stack.

## Verification and contracts

```bash
source scripts/use-java25.sh
python3 scripts/contracts.py
python3 scripts/check-contracts.py
./mvnw clean verify
```

On Windows with Java 25 and Docker configured use `mvnw.cmd clean verify`. The two input exports are read from [docs/contracts](docs/contracts) by default. Pass their directory as the first argument of the Python command to override that path. Both exports are CSV text, including the file with the XLS suffix. The generator checks method/path correspondence and schema references. It writes [OpenAPI](src/main/resources/static/openapi.json), the [Postman collection](docs/Copyrights-UK.postman_collection.json) and [traceability matrix](API_TRACEABILITY_MATRIX.csv). These map 57 MVC operations, three management endpoints and an external signed S3 PUT. The matrix identifies mapping coverage only. Initializr input evidence is in `docs/initializr-original.zip` and `docs/initializr-metadata.json`.

JUnit, Mockito, MockMvc, PostgreSQL and RustFS Testcontainers, HTTP and TCP fixtures and the Modulith verification run through Maven. See `target/surefire-reports` and `target/site/jacoco/index.html`. The verify gate requires 80% line and 80% branch coverage of application classes. The separately compiled Keycloak SPI has its own runtime and needs independent provider acceptance tests. Never infer provider acceptance from a passing mocked payment or storage test.

For a document-only check, run `python3 scripts/check-contracts.py /path/to/excel` without launching Java or Docker. For a sequential Maven run on a Linux host with a systemd user session, use the following command after sourcing the toolchain script. The limits apply to Maven and its forks. Docker containers run outside this scope.

```bash
JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=1 -XX:+UseSerialGC -Xmx640m -XX:TieredStopAtLevel=1" \
  systemd-run --user --quiet --scope -p CPUQuota=10% -p CPUQuotaPeriodSec=10ms -p MemoryMax=1600M \
  nice -n 18 ./mvnw -B -ntp -DforkCount=1 -DreuseForks=false -Djunit.jupiter.execution.parallel.enabled=false clean verify
```

## Use the API

Use the OpenAPI document for per-operation requirements. Sessions use a server-side JDBC session and encrypted access and refresh tokens. Send the XSRF-TOKEN cookie value as X-XSRF-TOKEN on authenticated browser changes. Service clients can use Bearer tokens with the configured issuer and audience. The API validates signed tokens against the realm JWKS, maps realm roles and checks resource ownership. A step-up requires a recent authentication time and trusted multi-factor method. Use a fresh UUID Idempotency-Key for each command, the same key and payload on retry, and If-Match from the resource ETag for conditional edits. Keep signed URLs and tokens out of logs.

For dispatch, read the `X-Order-ETags` response header from GET /api/v1/admin/orders as a JSON object. Select the quoted version using the order ID, and send it unchanged as If-Match on the fulfillment PATCH. Reload the queue on a version conflict. Dispatch queues a notification for the purchaser. In Postman use the cookie jar and set csrfToken from XSRF-TOKEN for session refresh and logout.

Registration, upload, checkout and orders coordinate through Java facades. Audit, account, payment, evidence, fulfillment, duplicates, transfer, privacy and operations have separate module boundaries. The database holds a signed-event inbox, job queue and transactional outbox. Workers claim leases and retry recoverable failures. Check the audit trail and provider state before requeuing a failed job. The management interface exposes /actuator/health/liveness, /actuator/health/readiness and /actuator/prometheus.

## Production configuration

The default profile is prod. Never reuse the local secrets, certificates or realm. Read [ASSUMPTIONS.md](ASSUMPTIONS.md) before enabling a real environment. Provide the properties referenced in application.yml and application-prod.yml through a secret manager. Set COPYRIGHT_POLICY_FILE to an absolute YAML file with a reviewed copyright.policy section. Use the [blank policy template](docs/production-policy.template.yml) for review. It is intentionally incomplete. Keep the approved copy outside source control. Deploy only the application JAR to the application runtime. Install the classified keycloak-provider JAR into a matching Keycloak 26.8.2 image and rebuild that image. The SPI uses release 21 bytecode for the provider host while Maven and the application use JDK 25. Revalidate this SPI on each Keycloak upgrade.

Provision separate versioned staging and Object Lock vault buckets, KMS encryption and signing keys, a matching signing certificate chain, SES sender identity, trusted timestamp service, ClamAV, PostgreSQL backups, secure cookies, HTTPS issuer and callbacks, Stripe keys and webhook signing secret. Configure lifecycle cleanup of incomplete multipart sessions and review orphan versions before removal. Do not use Docker Compose as a production deployment. Validate IAM policies, lock retention, signature trust, mail delivery, provider outage recovery and webhook replay with approved accounts before release.
