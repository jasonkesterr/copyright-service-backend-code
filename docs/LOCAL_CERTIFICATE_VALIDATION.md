# Local certificate validation

On 15 December 2026 the eight focused checks passed with Java 25. The full offline build repeated all eight successfully. The tests exercise the production certificate validation code with temporary CAs and loopback endpoints. The development OpenSSL authority was checked separately. Production trust material was unavailable.

## What passed

| Test | Local evidence |
| --- | --- |
| ProductionChecksTest (2) | Production configuration checks reject missing or blank trust and CRL settings, mixed development profiles and unsafe production values. |
| CertificateTrustTest (4) | A trusted leaf and intermediate validate. An unrelated root embedded in the supplied chain cannot override the configured root. Missing intermediates, CA leaves, TLS or timestamp EKU on a PDF signer, invalid dates, missing, stale, incomplete or wrongly signed CRLs and revoked leaves or intermediates are rejected. |
| KmsSigningTest (1) | The AWS SDK contacted a temporary local KMS fixture. The detached PDF signature verified. Changed content, corrupt signatures, denial, mismatched keys, inappropriate usage or algorithms and revocation after startup blocked success. Revocation prevented additional KMS signing calls. |
| TimestampTrustTest (1) | A temporary RFC 3161 signer returned a valid token bound to the digest. Nonce replay, wrong media type, an untrusted issuer, revoked signer and incorrect digest length failed. The development profile also accepted a valid reply without production CRLs. |

OpenSSL 3.0.13 independently accepted the development signer for timestamp signing, verified a new timestamp against its original request and rejected a single-byte addition to the sample. This check used a temporary serial counter and left the development authority unchanged.

## Repeat the focused run

Run from the project directory with JDK 25, the Maven Wrapper distribution and dependencies cached locally. The command uses a Linux systemd user session. No Docker services, production credentials or Internet connection are needed for this subset. The full offline build instructions are in [VERIFICATION.md](../VERIFICATION.md).

```bash
source scripts/use-java25.sh
(
  unset AWS_PROFILE AWS_DEFAULT_PROFILE AWS_ACCESS_KEY_ID AWS_SECRET_ACCESS_KEY AWS_SESSION_TOKEN
  unset AWS_ENDPOINT_URL AWS_ENDPOINT_URL_S3 AWS_ENDPOINT_URL_KMS AWS_ENDPOINT_URL_SES AWS_ENDPOINT_URL_SESV2
  unset HTTP_PROXY HTTPS_PROXY ALL_PROXY http_proxy https_proxy all_proxy
  export AWS_EC2_METADATA_DISABLED=true AWS_CONFIG_FILE=/dev/null AWS_SHARED_CREDENTIALS_FILE=/dev/null
  export NO_PROXY=localhost,127.0.0.1
  export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=1 -XX:+UseSerialGC -Xmx640m -XX:TieredStopAtLevel=1"
  systemd-run --user --quiet --scope -p CPUQuota=10% -p CPUQuotaPeriodSec=10ms -p MemoryMax=1600M \
    nice -n 18 ./mvnw -o -B -ntp -DforkCount=1 -DreuseForks=false \
    -Djunit.jupiter.execution.parallel.enabled=false -Djacoco.destFile=target/certs.exec \
    -Dtest=CertificateTrustTest,TimestampTrustTest,KmsSigningTest,ProductionChecksTest test
)
```

## Production inputs

Use read-only files outside the repository. Supply only public certificates and issuer CRLs in these files. Keep the private signing key in KMS.

| Setting | Required material |
| --- | --- |
| SIGNING_CERT_PEM | Signing leaf first, then its issuing intermediates. RSA for SHA256withRSA. If EKU is present it must include document signing (1.3.6.1.5.5.7.3.36). |
| SIGNING_TRUST_PEM | Independently approved PDF signing CA anchors. Each configured CA is directly trusted. Keep normal intermediates in the chain. |
| SIGNING_CRL_PEM | Current issuer CRLs for each non-anchor PDF certificate, including intermediates. |
| SIGNING_KMS_KEY | The matching KMS public key must support SIGN_VERIFY and RSASSA_PKCS1_V1_5_SHA_256. |
| TSA_TRUST_PEM | Independently approved timestamp CA anchors. Replace the local example before production. |
| TSA_CRL_PEM | Current issuer CRLs for all non-anchor certificates in the TSA path. |
| TSA_URL | Approved HTTPS RFC 3161 endpoint returning application/timestamp-reply with signer and any necessary intermediates. |

During startup the PDF signer checks its path before contacting KMS. The TSA loads its roots and checks CRL presence and dates. The actual TSA chain and CRL signatures are checked when a token is received. The JDK validates the current path and revocation state. Certificates must also be valid at signing time. The token verifier checks the timestamp signing purpose, signature and request binding. These checks apply to newly issued evidence. They do not revalidate historical deposits or change the public verification endpoint.

CRLs are read on every operation. Publish complete replacements atomically before any nextUpdate deadline. Missing, stale or unverifiable data prevents issuance. Monitor expiry independently. Restart after rotating CA roots or the PDF certificate. The JDK 25 SUN PKIX implementation uses local collection stores. Leave AIA issuer download, CRL distribution point fetching, OCSP and end-entity-only revocation checks disabled. Recheck this behaviour after JDK changes.

## Pending acceptance

The issuer and security owner must review the anchors, CRL distribution and renewal process, algorithm and usage policy and handling of historical signatures. A real KMS public-key match and signing grant, trusted provider response and independent validation of a production PDF remain unverified. No private keys or real provider requests are required to repeat the tests above.
