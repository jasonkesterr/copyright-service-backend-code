# Separating module databases

## Operating states

| State | Ownership | Deployment |
| --- | --- | --- |
| 1 | One PostgreSQL database, 14 isolated schemas, independent histories and restricted pool logins | One Spring application hosts the public API and workers. |
| 2A | Any subset of those schemas moves to dedicated databases with the same names, types, keys and roles | Set the owning module's URL and credentials. Existing repositories, domain objects and REST contracts stay in place. |
| 2B | An extracted module also owns its process and journal | The first executable extraction is audit. The same artifact supplies either the public gateway or the private participant. Additional service extractions need explicit contracts and acceptance tests. |

Each application replica uses a stable Narayana node identifier, private object store and XA-capable PostgreSQL pools. A deployable arrangement must preserve the node identity, XA resource names, recovery credentials and journal across restarts. Never run two coordinators with one identity or journal. Test failover separately from connection failover. A backup of one resource alone cannot determine the outcome of transactions spanning resources.

## Database-only move

The following procedure uses a write pause. It prioritizes correct cutover over availability. Rehearse with representative volumes before selecting the outage window.

1. Inventory the owning tables, sequences, triggers, grants, migration history, retention schedule, upstream commands and pending jobs. Verify the application uses the module's pool and no operational script assumes an unqualified name. Disable cross-schema reporting. Export the role membership manifest separately.
2. Provision an empty target database with compatible encoding, collation, time zone, engine version, extensions, private connectivity and prepared transaction capacity. Install the module's group roles and grant its runtime and migration logins. Do not create application tables or start writers yet.
3. Drain worker leases, reject new writes for affected workflows and wait for open and prepared transactions to resolve. For the first move pause the gateway and all workers. Confirm no in-flight provider update can be lost. Preserve incoming webhooks for provider retry. Record the checkpoint and a recovery point for the original environment.
4. Use a custom-format schema dump with the Flyway history included. Verify the archive checksum. Restore to an empty target with the same group roles. If the bootstrap already created the target schema, omit the archive's CREATE SCHEMA item using a reviewed pg_restore list. Never remove the history records or change checksums.
5. Compare migration versions, owner and runtime permissions, row counts, checks, indexes and a canonical digest of ordered keys and revisions. Reconcile the work-to-version chain, hashes, paid totals, refund IDs, leases, event receipts and outstanding idempotency keys relevant to the module. Verify the old application cannot write to the new target.
6. Change only the module connection settings. Start one isolated application instance with outbound processing fenced. Check Hibernate validation, authenticated reads, test writes with rollback, command replay and outbox delivery. Run a two-resource test and inspect both databases for stranded prepared transactions. Enable writers on the new side only, then restart workers gradually.
7. Keep the original schema read-only until the rollback window expires and reconciliation has been signed off. Avoid name fallback or dual writes. Restrict subsequent access and retire the original under the retention policy.

Example for an empty target on a cluster where the group roles already exist. Use service names from a protected PostgreSQL service file. The paths refer to an encrypted staging volume.

```bash
umask 077
pg_dump --dbname=service=source --format=custom --schema=registration --file="$STAGE/registration.dump"
sha256sum "$STAGE/registration.dump" > "$STAGE/registration.sha256"
sha256sum --check "$STAGE/registration.sha256"
pg_restore --dbname=service=target --single-transaction --exit-on-error "$STAGE/registration.dump"
```

On a new cluster create the group roles first in a separate administrative database using the module bootstrap. PostgreSQL roles are cluster-wide but the schemas created by that step stay in the administrative database. Restrict access to it. Apply target database hardening separately and revoke public schema creation.

```yaml
copyright:
  database:
    registration:
      url: ${REGISTRATION_DB_URL}
      username: ${REGISTRATION_DB_USER}
      password: ${REGISTRATION_DB_PASSWORD}
      pool-size: 4
  xa:
    node: ${UNIQUE_STABLE_NODE}
    journal: ${PRIVATE_PERSISTENT_JOURNAL}
```

**Rollback** before releasing writes consists of fencing the target and restoring the previous module URL, login and permissions. After writes resume, first freeze all affected resources and reconcile new records, replay keys and transaction decisions back to a validated recovery target. A URL reversal alone loses new writes. Escalate uncertain settlements, transfers or retention actions for manual review.

## Private audit participant

Keep the public gateway responsible for HTTP authentication, route permissions, request validation and the existing audit response contract. The extracted process loads only the audit persistence unit and service. It accepts the versioned append and query operations over a mutually authenticated gRPC connection. No SQL or Java class name is supplied by the caller. A narrow trust store is essential because the authenticated coordinator is authorized to query audit records and issue XA decisions.

Provision and migrate the audit schema before starting the node. Set each process's environment independently. Do not place private keys or passwords in this repository, command-line arguments, shared logs or the application image.

| Setting | Gateway | Audit process |
| --- | --- | --- |
| COPYRIGHT_RUNTIME | gateway | audit |
| COPYRIGHT_AUDIT_REMOTE | true | unset |
| COPYRIGHT_AUDIT_HOST | private DNS name matching the server certificate | unset |
| COPYRIGHT_AUDIT_PORT | peer port | listener port |
| COPYRIGHT_AUDIT_CERT, COPYRIGHT_AUDIT_KEY | client certificate chain and private key file paths | server certificate chain and private key file paths |
| COPYRIGHT_AUDIT_TRUST | dedicated server trust PEM | dedicated client trust PEM |
| COPYRIGHT_XA_NODE, COPYRIGHT_XA_JOURNAL | gateway identity and volume | unique participant identity and volume |
| COPYRIGHT_DATABASE_AUDIT_URL, COPYRIGHT_DATABASE_AUDIT_USERNAME, COPYRIGHT_DATABASE_AUDIT_PASSWORD | omit | restricted audit database connection |
| Other service configuration | normal gateway settings and non-audit database logins | omit |

Run `java -jar target/copyright-service-0.0.1-SNAPSHOT.jar` for each process. Start the private node first. Keep its port behind a network policy permitting the authorized coordinator alone. Never publish the XA control listener to the internet. Do not enable the remote switch until the certificate chain, hostname and client identity have been tested. The node requires direct environment settings rather than gateway profile files.

The coordinator enlists one remote branch per transaction. The participant imports its Xid and suspends thread association after every call. A failed invocation marks the local transaction for rollback. Recoverable database pools are registered with Narayana, and the bridge supplies a recovery resource. Durable logs and the PostgreSQL prepared rows remain the source of truth for interrupted decisions. Fault-inject process and disk loss, delayed network responses, half-completed commits and restart with outstanding branches before using the split-process mode in production.

## Further separation

Move low-coupling modules first and keep checkout, orders, registration, payment and upload together until their invariants have specific failure tests. For each future process, expose a limited, versioned private facade, replace its gateway adapter, disable its local persistence unit and remove its database credentials from the gateway. Test propagation of resource authorization, tenant or subject context and idempotent request keys. Never pass provider secrets or entity graphs through a general remote method dispatcher.

If a managed database or network cannot support two-phase commit, do not turn off XA in the existing path. Replace the coordinating use case with a durable state machine. Record the command and outbox in the owning local transaction, relay each event at least once, and commit the receiver's inbox marker with the local effect. Persist sufficient versioned command data at the source before switching away from the synchronous handoff. Use bounded retries, timeouts, an operator review queue and idempotent compensation. A cancelled unpaid reservation can release a freeze. A settled payment requires reconciliation and any approved refund. An immutable deposit cannot be undone by deleting its object.
