# Backend verification

## Modular database branch • 15 December 2026

The sequential clean verification completed at 15:12 IST. Java 25, Maven Wrapper, Spring Boot 4.2.0 and PostgreSQL 17 Testcontainers ran locally. The build used a 20% single-core quota and 1600 MiB memory scope for Maven and its test forks. Docker ran outside that scope. All 47 Surefire tests passed with zero failures, errors or skips. There were no additional Failsafe classes. The application and provider JARs both passed ZIP integrity checks.

| Check | Recorded result |
| --- | --- |
| JaCoCo line gate | 3,343 of 3,658 lines, 91.39% |
| JaCoCo branch gate | 1,144 of 1,408 branches, 81.25% |
| Spring Modulith | Module dependency and visibility verification passed |
| DatabaseModelTest | 14 isolated histories, 58 versioned migrations, one shared database, 14 separate databases, five standalone exports, access restrictions, constraints, transaction rollback, backup and restore |
| CopyrightServiceApplicationTests | All 16 passed with the new module data sources, JPA validation, encrypted replay, registration, quote, order, payment, transfer and dispatch flows |
| XaBridgeTest | A coordinator and a separate JVM participant committed and rolled back marker writes over mTLS |
| AuditNodeTest | The application audit process committed two events, rolled back two others and returned the correct filtered and paginated result |
| API contracts | All 61 catalogue entries and 26 schema rows checked. Both source documents matched the workspace originals byte for byte. |
| ERD and dictionary | All 629 columns and 23 foreign keys mapped. Each diagram cell reference and the 16 diagram pages were checked. |
| Application JAR SHA-256 | `897e60b2ad6e98ed83f4fe961ce211c3b5aecd285329b59b458a2d656837c392` |
| Keycloak provider JAR SHA-256 | `9a16556dda44575025650cabd515ab3450f879d52908282a89851977f44919fc` |

```bash
source scripts/use-java25.sh
./mvnw -B -ntp -DforkCount=1 -DreuseForks=false -Djunit.jupiter.execution.parallel.enabled=false -Dmaven.artifact.threads=1 -o clean verify
python3 -B scripts/check-contracts.py
python3 -B scripts/database-sql.py --check
python3 -B scripts/database-docs.py --check
```

Remove `-o` to obtain dependencies on the first build. The test databases were disposable. The remote audit test used a real child JVM and coordinator adapter. Only audit has a separately runnable service mode. No process crash during the prepared phase, production network partition, legacy conversion, independent cluster disaster recovery, live provider acceptance or production deployment was performed. The Keycloak SPI and child JVM code are outside the parent JaCoCo execution data.

---

## Earlier baseline • commit 946e838

The following historical results and hashes describe the preceding public-schema build.

The clean build finished on 15 December 2026 at 01:02 IST. Maven built the application and classified Keycloak provider, and passed the test, module and coverage checks. No frontend change, publication or production integration was performed.

## Reproduce the checks

Use JDK 25 and Docker with PostgreSQL and RustFS test images available. The successful run used the Maven Wrapper with locally cached dependencies. Omit `-o` on a fresh checkout to resolve dependencies. Use the catalogue directory containing the original XLS and CSV exports for the separate contract check.

```bash
source scripts/use-java25.sh
./mvnw -o -B -ntp -DforkCount=1 -DreuseForks=false -Djunit.jupiter.execution.parallel.enabled=false clean verify
python3 scripts/check-contracts.py docs/contracts
```

The build ran in a systemd user scope with a 10% single-core quota and 1600 MiB memory limit. JVM options were `-XX:ActiveProcessorCount=1 -XX:+UseSerialGC -Xmx640m -XX:TieredStopAtLevel=1`. The Docker daemon runs separately. Test classes ran in sequence. The development Compose stack stayed off.

## Results

Maven Surefire ran 44 tests with zero failures, errors or skips. Failsafe had no additional test classes. The integration tests are part of Surefire.

| Test class | Passed | Checks |
| --- | ---: | --- |
| CopyrightServiceApplicationTests | 16 | PostgreSQL, Flyway, MockMvc, signed JWTs, HTTP sessions, management, registration and order workflows |
| ModulesTest | 1 | Spring Modulith verification of cycles, visibility and dependency rules |
| IdentityTest | 2 | Token validation, OIDC and session behaviour |
| ProductionChecksTest | 2 | Configuration validation |
| FailurePolicyTest | 4 | Job failures, untrusted webhooks, policy checks and request limits |
| StorageTest | 2 | RustFS version pinning, multipart PUT, Object Lock, encryption headers and access denial |
| KmsSigningTest | 1 | SDK signing, digest handling, key usage, algorithm, mismatched key, revocation and invalid signatures |
| CertificateTrustTest | 4 | CA and intermediate trust, purposes, dates, missing or invalid CRLs and chain revocation |
| TimestampTrustTest | 1 | RFC 3161 response, nonce replay, trust, content type and revocation over loopback |
| SesDeliveryTest | 1 | SDK message handling, encrypted job payload, verified dispatch and rejection |
| AdapterTest | 4 | Payment and identity HTTP fixtures, antivirus protocol and detached PDF signature |
| LifecycleTest | 6 | Pricing, version conflicts, transfers, payment binding, refunds and dispatch |

JaCoCo measured 2,990 of 3,158 lines (94.68%) and 1,080 of 1,268 branches (85.17%). Both 80% checks passed. The separately built Keycloak SPI runs outside the application coverage report. Local results are in `target/surefire-reports` and `target/site/jacoco/index.html`.

The application has 13 functional modules plus shared code. Three Flyway migrations applied to an empty PostgreSQL database, creating 23 application and session tables. The offline contract checker passed for all 61 entries, 26 source schema rows and local references. The test compared the set of 57 registered MVC method and path pairs with OpenAPI and checked anonymous access to the protected routes. The other four entries are the three management resources and the external signed S3 part upload. No missing route was found. The checks do not prove every combination of input, provider outcome, role and status.

## Browser and management regression tests

A prior development smoke test stopped with HTTP 403 on draft creation. The new loopback test exercises Tomcat with a cookie jar, JDBC sessions, locally signed RSA tokens and a local public-key endpoint. The identity provider response is supplied by a fixture. The API retained the initial address and CSRF cookie through profile retrieval. It rejected a missing header, accepted a valid draft submission, replayed the draft, rotated the session on refresh, replayed the refresh without another provider call, and denied profile access after logout.

The test setup originally changed the CSRF repository through the MockMvc helper and disabled Prometheus through the test defaults. The corrected tests supply explicit cookies and headers and enable metrics. On a separate management port, liveness, readiness and Prometheus each returned 401 without credentials, 403 for USER and 200 for MONITORING. These tests use the production security filters.

## Artifact verification

The two JARs passed archive CRC checks and matched the compiled output files. SHA-256 hashes for this build follow.

| File in target | SHA-256 |
| --- | --- |
| copyright-service-0.0.1-SNAPSHOT.jar | `5491170e2ed5391c8e55842401006042bb05f0cfe84ae37fdaa2f08c2279ad27` |
| copyright-service-0.0.1-SNAPSHOT-keycloak-provider.jar | `49131eae602d3d8e1c152717227c74557862f1306d0a811585929ba8df6a2ab4` |

## Isolated Keycloak authentication and MFA on 15 December 2026

The [Keycloak acceptance run](docs/LOCAL_KEYCLOAK_TEST.md) passed with the two previously built JARs whose SHA-256 values appear above. This separate Python integration run used Keycloak 26.8.2, the compatibility provider, PostgreSQL, Mailpit and RustFS. The Java sources and binaries were unchanged. The earlier Maven results and JaCoCo figures exclude this separate exercise.

The API denied unverified login, password-only export, expired and reused challenges, malformed and incorrect OTPs, missing CSRF headers and all five retired session cookies. Hosted OIDC with PKCE completed enrolment. A valid second factor enabled a verified profile export. Both refresh retries preserved the response and rotated cookie. The successful run removed its test project. An earlier mailbox readiness failure and an interrupted runtime were cleaned up before the successful run. No production realm, external email or provider account was involved.

## Local certificate checks on 15 December 2026

The eight [focused tests](docs/LOCAL_CERTIFICATE_VALIDATION.md) passed in isolation and again as part of the 44-test clean build. The production adapters used generated keys and temporary trust chains. Separately, OpenSSL accepted the existing development timestamp signer, verified a fresh reply and rejected a changed input. The check used a temporary serial file. No real issuer bundle, AWS key or hosted timestamp was tested. The production profile was exercised at the adapter and configuration level only.

## Offline AWS checks on 14 December 2026

All four [AWS integration tests](docs/LOCAL_AWS_TESTS.md) passed in sequence and were included in the 39-test build that day. The local S3 service rejected deletion under compliance retention. The KMS and SES SDK tests used local signed requests and temporary fixtures. No real cloud operations or email delivery occurred. The application JAR matched the previous build byte for byte. The rebuilt Keycloak archive had different file permission metadata. All contained files matched the earlier build.

## Local integration on 14 December 2026

After Maven completed, the packaged application ran with the loopback development stack. Dependencies were started one by one under temporary quotas. These earlier integration checks are separate from the Maven suite. The mounted provider in that run had SHA-256 `92baaa5f66a9afec4a37dc65016889da81bc4b86e8f23f107fa2403775bd8431`. The service and all containers were stopped after the checks, with their volumes preserved.

| Check | Result |
| --- | --- |
| Registration and verification | Mailpit delivered a single-use verification code. First use returned 204 and reuse returned 410. The verified account kept the initial address. |
| Browser and draft | Missing CSRF header returned 403. The valid request and replay returned the same 201 result. |
| Deposit | Local presigned PUT and completion succeeded. ClamAV screening reached CLEAN. Both generated samples matched the original size, SHA-256 and SHA-512 in PostgreSQL and had a storage version. |
| Quote and session | Five-year test quote was GBP 60 including tax. Refresh replay matched. Logout invalidated access. No order or payment was submitted. |
| Password reset | Request returned 202, confirmation 204, token replay 410 and the former password 401. |
| Hosted identity | Keycloak 26.8.2 completed OIDC with PKCE and manual TOTP enrolment. Callback returned the correct account. |
| Step-up and privacy | The password alone left the profile inaccessible. A valid OTP completed the challenge. Challenge replay returned 410. A profile export reached READY, and the signed local download matched the test email. |
| Infrastructure | OpenSSL verified a local RFC 3161 response using the development CA in a separate check. The local vault reported Object Lock enabled. The served OpenAPI matched the source bytes. Swagger UI returned 200. Anonymous management requests returned 401. |

The first live recovery request exposed a missing response media type in the Keycloak extension. The response now includes a JSON acknowledgement for both known and unknown addresses. The initial TOTP validation omitted the authenticator identifier. The provider now uses the enrolled default credential and the Keycloak OTP provider type. Both checks passed after the provider was rebuilt and reloaded. The separate scripts are [registration](scripts/smoke-local.py) and [identity](scripts/smoke-identity.py).

Test records remain local, including fictional identities, two unpaid drafts with their sample deposits and a temporary profile export. The final database check counted no orders, payment webhook events or authenticated browser sessions. A separate startup check with the production profile and no COPYRIGHT_POLICY_FILE exited with status 1 at configuration loading. The [blank policy template](docs/production-policy.template.yml) matches all 20 configuration fields and 12 price keys in the local profile.

## Isolated payment acceptance on 14 December 2026

The [local payment test](docs/LOCAL_PAYMENT_TEST.md) used the same application and provider as the earlier development stack run. Its records were separate from the unpaid workflows. The SDK connected exclusively to a loopback fixture using generated credentials. This run supplements the Maven tests and does not change the JaCoCo measurement.

| Check | Observed result |
| --- | --- |
| First order | One GBP 60 order cancelled, registration returned to draft and retry after cancellation returned 409. |
| Second order | One GBP 60 simulated settlement and one completed order. Repeated creation and retries reused the correct order and intent. |
| Webhooks | An altered payload, a live-mode event and a stale signature each returned 400 without an inbox row. A signed premature event left the order pending. Four accepted deliveries resulted in three processed inbox rows, including a duplicated event and a distinct repeat notification. |
| Processing | Two preparation jobs, three webhook jobs and one sealing job completed. The audit recorded one cancellation, one settlement and one certificate issuance. |
| Customer evidence | The unpaid receipt returned 409. After settlement the PDF showed GBP 60.00. The active registration had one sealed version and one certificate. Public verification matched the manifest digest. Poppler verified the PDF signature without external chain validation. |
| Independent readback | The RustFS retention API reported COMPLIANCE and future retention dates for the deposit, manifest, timestamp and certificate versions. SHA-256 and SHA-512 matched for the deposit and manifest. OpenSSL verified the timestamp against the local CA and rejected a modified manifest. The certificate contained the manifest SHA-256. |
| Isolation | The API logged out, the authenticated session count returned to zero and all temporary services were stopped. Teardown discarded the test database and object store. The original development volumes remained in place. |

## Remaining acceptance work

The payment simulator does not demonstrate external webhook delivery, provider settlement, externally trusted evidence sealing or carrier dispatch. No approved provider accounts or production policy were available for this run. Verification still requires Stripe test-mode settlement and reconciliation, isolated AWS S3 Object Lock, KMS and SES resources, trusted timestamp and signing chains, production identity configuration and reviewed business policies. See [ASSUMPTIONS.md](ASSUMPTIONS.md).

Keycloak reports an internal extension interface. Its session creation and timestamp APIs have removal warnings. The compiler also reported unchecked timestamp adapter usage, and Mockito dynamically attached its agent under Java 25. Review those warnings before upgrades.
