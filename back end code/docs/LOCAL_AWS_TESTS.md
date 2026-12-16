# Offline AWS integration checks

All four AWS adapter tests passed in the 44-test clean build on 15 December 2026. The tests use the AWS SDK for Java, generated credentials, loopback HTTP and an isolated RustFS test container. No AWS account, live credentials, real email address or development database is required.

## What passed

| Test | Direct observation | Limit |
| --- | --- | --- |
| StorageTest.multipartAndLockedVersions | RustFS accepted a presigned multipart upload. A later write to the same staging key did not change the bytes sealed from the earlier version. Compliance retention could be extended, a shorter request left it unchanged, and deletion of the locked test version returned 403. A signed export read the pinned version after replacement. Aborting left no open multipart upload. | Local S3-compatible behaviour only. Real bucket configuration, IAM and retention enforcement require separate acceptance. |
| StorageTest.encryptedVaultWritesFailClosedWhenAccessDenied | The SDK sent the configured KMS key, aws:kms encryption and compliance retention on the vault copy and manifest PUT. The loopback endpoint returned 403 on each. Both calls surfaced as 503 with no extra fallback request. | This exercises the encryption request and failure path. The fixture does not encrypt stored objects. |
| KmsSigningTest | The signer requested a public key and sent a 32-byte SHA-256 digest for RSA signing. The temporary key produced a detached PDF signature. Verification rejected changed content. The application rejected a corrupt provider signature, denied signing and a mismatched certificate. | The test uses a temporary CA hierarchy, issuer revocation lists and a software key. No HSM, production key policy or public certificate chain was tested. |
| SesDeliveryTest | A decrypted UTF-8 message and a verified dispatch notification arrived in the test inbox. Invalid encrypted data and an unverified recipient produced no message. A simulated rejection triggered job failure handling and prevented false completion. | No message left the process. Sender approval, deliverability, quotas and bounce notifications are outside this test. |

KMS and SES use the actual Java SDK request serialization and response handling. The test substitutes the SDK client factory to direct calls to a server bound to 127.0.0.1. The server verifies the AWS Signature Version 4 request, service, region and payload before processing the operation. The dispatcher test uses a mock job repository. These fixtures implement only the operations used in the tests. See [certificate validation](LOCAL_CERTIFICATE_VALIDATION.md) for the production trust settings and test boundaries.

## Repeat locally

Run from the project root with the Java 25 toolchain, Maven distribution and dependencies already cached. Use a local Docker daemon with the pinned RustFS and Ryuk images already installed. The following Linux commands use a systemd user scope and keep the test classes sequential. The targeted run writes a separate coverage data file and leaves the full-build coverage report alone.

```bash
set -e
source scripts/use-java25.sh
docker image inspect rustfs/rustfs@sha256:69bd3c4d8d79b74723bfd68c9fbd9085155d4d4b44a5a136d87502f3075cc68c >/dev/null
docker image inspect testcontainers/ryuk:0.14.0 >/dev/null
(
  unset AWS_PROFILE AWS_DEFAULT_PROFILE AWS_ACCESS_KEY_ID AWS_SECRET_ACCESS_KEY AWS_SESSION_TOKEN
  unset AWS_ENDPOINT_URL AWS_ENDPOINT_URL_S3 AWS_ENDPOINT_URL_KMS AWS_ENDPOINT_URL_SES AWS_ENDPOINT_URL_SESV2
  unset HTTP_PROXY HTTPS_PROXY ALL_PROXY http_proxy https_proxy all_proxy
  export NO_PROXY=localhost,127.0.0.1 AWS_EC2_METADATA_DISABLED=true
  export AWS_CONFIG_FILE=/dev/null AWS_SHARED_CREDENTIALS_FILE=/dev/null
  export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=1 -XX:+UseSerialGC -Xmx640m -XX:TieredStopAtLevel=1"
  systemd-run --user --quiet --scope -p CPUQuota=10% -p CPUQuotaPeriodSec=10ms -p MemoryMax=1600M \
    nice -n 18 ./mvnw -o -B -ntp -DforkCount=1 -DreuseForks=false \
    -Djunit.jupiter.execution.parallel.enabled=false -Djacoco.destFile=target/aws-local.exec \
    -Dtest=StorageTest,KmsSigningTest,SesDeliveryTest test
)
```

An intentional MessageRejectedException warning is expected in the SES failure test. Use the test results in `target/surefire-reports` to distinguish this from a failed build. The [verification record](../VERIFICATION.md) covers the full offline build, checksums and provider limits.
