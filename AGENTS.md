# Copyright Service development

Preserve the source API catalogue and schemas. Use Java 25 and Spring Boot 4.2.0; do not change these versions without approval. This is one Maven application. Keep the static frontend outside this project unchanged.

Functional modules own persistence. Access another module only through its public facade, declared DTO interface, or event. Never access another module's repository or entity. Run the Modulith verification test after dependency changes.

All state-changing requests require resource authorization, validation and appropriate transaction/idempotency protection. Never trust payment results from clients. Never overwrite sealed evidence, downgrade retention or log secrets, signed URLs or deposited content. Missing production policy/configuration must fail closed.

Run ./mvnw clean verify before claiming verification. Keep the 80% line and branch coverage checks enabled; do not exclude business logic or replace real behavior with test-only successful responses. Report skipped/provider-dependent tests honestly.
