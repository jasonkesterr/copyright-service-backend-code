# Copyrights UK database design

## Installation boundary

This branch defines a **fresh PostgreSQL 17 baseline**. Use empty databases and fresh volumes. It replaces the former public-schema migration chain. It must never be applied to an existing deployment as an in-place upgrade. The provisioning scripts refuse the old public Flyway history and legacy account or registration tables. Keep any previous environment and backups intact until an independently rehearsed data conversion is approved.

The [catalogue](docs/contracts/Copyright_API_Catalogue.xls) and [schemas](docs/contracts/Copyright_API_Schemas.csv) define API behaviour. The [API matrix](API_TRACEABILITY_MATRIX.csv) maps operations to the owning controller. The database models persisted business facts. Request credentials, a pre-signed part PUT, provider redirects, monitoring responses and downloaded document bytes are outside the relational model. Keycloak owns credentials and authentication factors. Storage holds file bytes. The original documents and external REST routes are unchanged.

## Model and navigation

- [Editable diagrams](DATABASE_ERD.drawio) contain an ownership map, a complete physical model and one page per schema. Expand the canvas in diagrams.net and select a field to edit it.
- [Physical ERD](DATABASE_ERD.png) shows the 77 application tables and 629 columns. Follow the final referencing column to the parent header. Composite key order is recorded in the dictionary. The child symbols identify the referencing side. Unique constraints can further restrict cardinality.
- [Column dictionary](DATA_DICTIONARY.csv) records every type, nullability, default, key membership, related checks, local foreign keys, selected logical references, indexes, table triggers and grants. Permissions are table-level unless the grant file further narrows access. Review the migration SQL for column privileges and function bodies.
- The physical catalogue contains 77 primary keys, 29 additional unique constraints, 23 foreign keys, 122 checks, six business triggers and 180 indexes including constraint-backed indexes. These figures exclude PostgreSQL internals and 14 Flyway history tables.

## Logical model

A single PostgreSQL database hosts 13 business modules and one technical gateway schema. Each schema can move independently because all foreign keys reference the same schema. A module resolves a foreign identifier through a facade, an event or a stored snapshot. An identifier never authorizes the requester by itself.

| Owner | Local aggregate and cardinality | Boundary and integrity rules |
| --- | --- | --- |
| account | One external subject maps to one profile and up to two addresses | Shipping and billing use a composite key. Pending address data is encrypted before activation. |
| registration | One work has ordered authors, versions, ownership history, former subjects, certificates and renewals. One version has ordered file references. | Six category codes. A deferred composite key resolves the current version of the same work. File IDs may carry forward once per version. Original priority and sealed deposits have mutation guards. |
| upload | One owner quota, many sessions. Each multipart session has zero or more numbered parts. | Target type selects a version or local inheritance evidence draft. A clean result requires both verified hashes and a pinned storage version. |
| checkout | A quote has an ordered list of priced lines. Multiple lines can refer to one product. | Nine product codes. A frozen JSONB cart preserves the exact quote comparison. Lines preserve the individual product, quantity, tax and term. Policy supplies current pricing. |
| orders | An order has items and an item can have a frozen set of file rows. | The order retains the original purchaser and declaration. File digests and storage versions are copied at checkout. The total must equal subtotal, delivery and tax. |
| payment | At most one verified intent per order, many observations and possible refunds per intent | Provider event ID deduplicates incoming notifications even before an intent can be matched. No client secret or card data in the ledger. |
| evidence | Certificate issuance is unique per issuance scope and verification code | Immutable signed objects are pinned by bucket, key and version. Runtime updates are restricted to status and revision. Public verification exposes a subset through the application. |
| duplicates | One entitlement per purchased line, many time-limited claims | Claims cannot exist without a grant. The download count cannot exceed its configured allowance. |
| fulfillment | At most one shipment per order in the current all-pending-items dispatch operation | One or more items are recorded by the dispatch service. An order line cannot be dispatched twice. The shipment is independent of subsequent profile edits. |
| transfer | One open process per registration and many transitions per transfer | Partial uniqueness covers in-progress states. A different party reviews the request. Inheritance requires an evidence upload reference. A trigger captures changes per revision. |
| privacy | One subject can submit multiple export and erasure reviews | Store encrypted reasons and controlled export references. No automatic delete cascade into retained deposits. |
| audit | One immutable event per recorded action | Subject, resource, request, outcome and time are historical facts independent of resource retention. |
| operations | Durable job with one delivery notification and a consumer receipt per source event | Leases, token-checked completion, attempts, due times and failure codes support retries and competing workers. |
| gateway | One session has multiple attributes, with local cascade on expiry | Browser state and request counters have separate credentials from business persistence. |

### Catalogue and schema crosswalk

The numeric ranges below are inclusive. The API matrix contains the exact route and method for each ID. This table identifies the authoritative facts, including workflows that touch more than one owner.

| API numbers | Schema types or operations | Persistence |
| --- | --- | --- |
| 001–006, 030–035 | Profile, Address, password reset, verification, OIDC, MFA and sessions | Account profile, address, pending address and gateway session state. Keycloak validates passwords and OTPs. |
| 007–009, 012–013, 036–037, 041, 043 | Category, RegStatus, Author, RegistrationSummary, RegistrationDetail, RegistrationVersion and WorkFile | Registration, author, version, file, former-owner and renewal records. Renewal reads eligibility before any paid extension. |
| 010–011, 038–040, 042 | PartURL and PartETag | Upload quota, staged session and completed part metadata. The client sends 042 directly to object storage. Signed URLs are transient. |
| 014 | CartItem and ItemType | Checkout product, quote and priced lines. |
| 015–017, 020 | OrderStatus, OrderSummary, OrderDetail and OrderItem | Frozen orders, lines, file references, accepted declaration and computed receipt. |
| 018, 046–047 | DownloadGrant and claim consumption | Duplicate grant and claim. Order service checks entitlement through the module boundary. |
| 019, 029 | Certificate and public verification | Evidence certificate and registration summary. Downloads resolve the pinned object. |
| 021–023, 027–028, 048–052 | TransferStatus, TransferSummary and inheritance documents | Transfer, transition history, upload evidence draft and registration ownership history. |
| 024, 044–045, 054 | StripeEvent, retries, cancellation and reconciliation | Verified webhook inbox, intent and attempt history, order state, refunds and durable jobs. |
| 025–026 | Physical fulfilment | Order queue plus a shipment and its item identifiers on dispatch. |
| 053, 055 | AuditEvent and job retry | Immutable audit events and operations job state. |
| 056–058 | Export and erasure requests | Privacy request, encrypted reason and versioned result location. |
| 059–061 | Health and metrics | Actuator reads runtime health and counters. No monitoring payload table. |

Page<T> and ErrorEnvelope are computed representations. Primitive conventions guide column types, response formatting and validation. Country-specific address validation and claimant policy remain in the application where the approved rules can be configured.

### Normalization and consistency

The model separates repeating collections from their parent rows and uses natural composite keys where collection order or scope matters. Subject and application IDs retain contract-compatible strings. Infrastructure events use UUIDs. Money is integer GBP pence. Timestamps use time zones, dates are calendar dates and Spring Session retains its framework epoch fields. The two term options remain five and ten years. The marketing demo is separate.

Deliberate duplication serves distinct lifetimes. Shipping addresses, accepted totals, frozen order files and quote snapshots describe a point in time. The registration certificate summary is a local read model, and the evidence record is authoritative for validation. Workflow payloads and serialized session data are opaque to reports. No views, cross-schema triggers, shared master table or foreign data wrappers are needed.

## Persistence and transactions

`ModuleDatabases` owns the pool registry. A fixed list selects the schema, Flyway location and login. `PersistenceUnits` registers ten JPA units with explicit schema mappings, repository packages and Hibernate validation. Gateway, operations, payment and fulfillment use JDBC. Shared infrastructure routes idempotency, session and job work to the owning pool. No business repository reads another schema. The primary data source belongs to the gateway. Admin connections in tests are fixtures only.

Spring transactions enlist the touched PostgreSQL pools through Agroal and Narayana. Even a single physical database may use several independent logins in one command. Each participating login needs a connection and PostgreSQL must support prepared transactions. Size the limit for concurrent prepared branches including recovery headroom. The local Compose value is 100. Do not deploy this setup behind transaction pooling that breaks XA. Each running replica needs a unique stable node ID and a private durable recovery journal.

Mutable aggregates use `@Version` and conditional ETags. The checkout quote is immutable. Worker transitions use row locks or conditional updates. Uniqueness protects retries, webhook events, invitation workflows and duplicate issuance. Keyed requests serialize on actor, route and command key. Reusing a key with a different payload or precondition conflicts. JDBC counters use atomic conditional changes.

Orders publish verified payment, refund and dispatch observations to owner-specific listeners in the same transaction. The producer outbox, operations inbox and job insertion commit together. `delivered_at` means durable handoff. The worker claims jobs with `FOR UPDATE SKIP LOCKED`, and applies provider-specific idempotency before marking completion. Auxiliary inbox and outbox tables allow a module to receive or emit future event types. They do not imply an external broker. Provider actions, SMTP, object locking and other network effects are outside PostgreSQL's rollback guarantee. Reconcile them with provider identifiers before retrying uncertain outcomes.

## Provisioning and access

1. Use the [local instructions](README.md) for disposable development. Local and test profiles provision roles and apply migrations. Each module runs under a derived, restricted local login. Do not give production application processes the local provisioning credentials.
2. For controlled environments, provision roles using the matching [bootstrap scripts](src/main/resources/db/bootstrap) or the combined [roles export](database_roles.sql). The DBA creates a separate LOGIN with membership only in `ukcs_<module>_app`. Create a separate migration login with permission to assume `ukcs_<module>_owner`. Group roles have NOLOGIN. Store login credentials in the secret manager. Restrict network access, database CONNECT and TLS at the installation boundary.
3. Apply the module's migrations as its owner. A controlled application launch can enable `copyright.database.migrate=true` with per-module migrator credentials. Remove these credentials and disable migration for normal operation. Validate the exact migration set before serving traffic. Runtime accounts cannot create tables or use other module schemas. The optional reader roles include sensitive business data. Grant them only to approved readers.
4. Configure each module with `copyright.database.<module>.url`, `.username`, `.password` and optional `.pool-size` (default 4). A common URL can be supplied through `DB_URL`. For migrations include `.migrator` and `.migration-password`. Use `copyright.xa.node` and `copyright.xa.journal` outside local/test. A durable volume must survive process replacement. Retain the application's other required identity, storage and policy settings.

The database boundary is the module login. Per-user ownership, access to former-owner history, step-up requirements and public projections remain service responsibilities. Use encrypted backups and volumes. Limit log access and avoid SQL bind-value logging. Keep browser identifiers, pending addresses, replay ciphertext and operational payloads out of analytics.

## Authoritative DDL

`src/main/resources/db/migration/<module>/` has one Flyway history per module. V1 defines relations, V2 adds relationships, checks and triggers, V3 adds access paths, V4 seeds reference data where applicable and V5 grants privileges. Bootstrap exists separately so schema ownership is established before Flyway creates its history. The combined scripts are for inspection or a **separate, empty** standalone installation. Never run them in addition to Flyway on the same database. Standalone installs have no Flyway history.

```bash
python3 -B scripts/database-sql.py --check
for phase in roles schema constraints indexes seed
do
  psql -X -v ON_ERROR_STOP=1 --single-transaction -f "database_${phase}.sql" "$EMPTY_DATABASE" || exit 1
done
```

Use a dedicated service definition or protected PostgreSQL password file. The final export includes grants after seeds. For future releases append migrations and update the export assembler when adding a new migration phase or an order dependency. Never edit an applied Flyway version. Regenerate and validate the exports with the model test before release.

```bash
python3 -B scripts/database-sql.py
./mvnw -Dtest=DatabaseModelTest test
python3 -B scripts/database-docs.py
python3 -B scripts/database-sql.py --check
```

The documentation generator requires Python 3, Pycairo and DejaVu Sans. It uses the model captured in `target/database-model.json`. Run `python3 -B scripts/database-docs.py --check` on the same rendering toolchain to detect drift. The test also creates a separate database for each schema, compares both installation paths, validates local constraints and access, and restores a custom-format backup.

## Performance and operations

Owner and time indexes support listings. Other access paths cover version lookup, former subjects, open transfers, queued work, missed leases and replay cleanup. Unique indexes arbitrate competing commands. Tune connection budgets across schemas and replicas, including recovery connections. Record query latency, wait events, lock age, queue age, pending prepared branches and connection pressure. Use representative data and EXPLAIN with buffers in staging before adding indexes or partitioning. Plan retention independently for job metadata, session state and legal evidence. Partitioning must preserve required uniqueness and retention locks.

See [separation strategy](DATABASE_MIGRATION_STRATEGY.md) and [recovery procedures](DATABASE_BACKUP_RECOVERY.md).
