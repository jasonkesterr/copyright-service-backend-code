# PostgreSQL backup and recovery

## Scope and prerequisites

Assign an operator and an independent reviewer. Document the approved recovery point, recovery time, archive retention, evidence retention, restore region and encryption key owners before going live. Record the application revision, PostgreSQL version, image digest, Flyway history per schema, the node-to-journal map, storage versions and Keycloak realm version with each recovery set. Keep the credentials and decryption keys separately in the approved secret store.

A logical database archive includes schema objects, local grants, data, indexes, constraints, triggers and Flyway history. It does not recreate cluster logins, unreconciled prepared transactions, Narayana journals, identity-provider state or object versions. Save reviewed role definitions and memberships without passwords. Back up identity, evidence objects, signing material, encryption keys and configuration separately under their own access policies. Application binaries and CSV exports cannot restore a deposit.

## Routine capture

1. Keep production base backups and continuous WAL archiving on encrypted, access-controlled infrastructure outside the database failure domain. Test that every required WAL segment is retrievable. Alert on archive failure, delayed backups, low disk space, prolonged locks, prepared branches and failed restore drills. Derive cadence and retention from agreed objectives.
2. For a coordinated logical backup stop admissions, pause external consumers and drain the workers and XA transactions. Record a business checkpoint and a recovery point on **every** database. Do not treat unrelated WAL positions as one cutoff. Keep the original coordinator journals and identify the final processed external events. Record unresolved work and withhold cutover until reconciled.
3. Use the following commands for a single fresh archive. `STAGE` must be a new directory on a protected encrypted volume. Configure the `copyright_backup` service to use a dedicated backup identity with the required visibility across schemas. Do not reuse a module application login or put a password in a command argument.

```bash
set -euo pipefail
umask 077
: "${STAGE:?Choose an empty encrypted staging directory}"
cd "$STAGE"
test ! -e copyright.dump
psql -X -v ON_ERROR_STOP=1 "service=copyright_backup" -c \
  "select database,owner,prepared from pg_prepared_xacts order by prepared"
pg_dump --dbname=service=copyright_backup --format=custom --file=copyright.dump
pg_restore --list copyright.dump > contents.txt
sha256sum copyright.dump contents.txt > archive.sha256
sha256sum --check archive.sha256
```

4. Check the object list for all expected schemas, Flyway histories and the reference tables. Store an authenticated copy of the checksums in the backup catalogue. Transfer archives using the organization's encrypted backup mechanism, restrict deletion and record successful verification. Do not treat checksums by themselves as authentication.
5. For multiple databases repeat the capture in the same fenced window. If a module-only export is required, use the [separation runbook](DATABASE_MIGRATION_STRATEGY.md). Verify all files before releasing the write fence.

## Logical restore drill

Use an isolated cluster with outbound email, payment and storage writes blocked. Do not issue restore commands against an active application endpoint. Provision the owner, runtime and reader group roles on the target cluster before restoring the archive. On a new cluster run the relevant bootstrap SQL in a separate restricted administrative database to create group roles. Recreate the least-privilege login memberships through the secret manager. Use an empty target database with matching encoding and locale and an administrative restore identity authorized to preserve ownership.

```bash
cd "$STAGE"
sha256sum --check archive.sha256
pg_restore --list copyright.dump > inspected.txt
pg_restore --single-transaction --exit-on-error --dbname=service=copyright_restore copyright.dump
psql -X -v ON_ERROR_STOP=1 "service=copyright_restore" <<'SQL'
select table_schema, count(*) as tables
  from information_schema.tables
 where table_type='BASE TABLE' and table_schema not in ('pg_catalog','information_schema')
 group by 1 order by 1;
select n.nspname, c.conname
  from pg_constraint c join pg_namespace n on c.connamespace=n.oid
 where not c.convalidated;
select count(*) as categories from registration.work_category;
select count(*) as products from checkout.product;
select count(*) as missing_current_version
  from registration.registration r left join registration.registration_version v
    on v.registration_id=r.id and v.version_number=r.current_version_number
 where v.id is null;
select status,count(*),sum(total_pence) from orders.customer_order group by status;
select count(*) as unmatched_seals from registration.registration_version v
 where v.status='SEALED' and not exists
 (select from registration.version_file f where f.version_id=v.id and f.status='SEALED');
select count(*) as outstanding from operations.durable_job where status in ('RUNNING','QUEUED');
SQL
```

Run these checks only for modules hosted on that target. Require zero missing versions, unmatched seals and unvalidated constraints. Confirm six categories, nine products and the expected migration history checksums. Compare ownership, schema privileges, application row counts, monetary totals and business checkpoints to the source records. Run ANALYZE for restored tables. Verify that audit mutations and cross-schema queries using runtime roles fail. Check Hibernate schema validation against the recovered data before allowing requests.

## Point-in-time recovery and uncertain outcomes

- Fence the old writers and preserve their journals and volumes as incident evidence. Identify the last consistent, approved target point, recover the base backup into new storage and replay the correct WAL timeline to the chosen point. For self-managed PostgreSQL, configure a tested `restore_command`, the selected `recovery_target_time` and a pause action with `recovery.signal`. For managed PostgreSQL, use the provider's isolated recovery workflow. Inspect the replay position and timeline before promotion.
- Inventory prepared branches with `pg_prepared_xacts`. Restore the matching coordinator journal and node identity for the same resource set. Never clone an active coordinator, reset a journal or guess a decision from transaction age. Compare durable decisions with participant state. Allow Narayana recovery under controlled conditions. Escalate missing or contradictory decisions before administrative resolution. Never automatically issue COMMIT PREPARED or ROLLBACK PREPARED during restore.
- Reconcile signed webhook IDs and settlement amounts against authoritative provider records. Check duplicate-grant usage, accepted transfers, outbox and inbox pairs, pending job leases and order states. Verify version-pinned manifests, file digests, timestamp tokens, retention locks and signing certificates. Preserve object locks even if the corresponding transaction was restored to an earlier state. Reapply verified privacy decisions made after the recovery point.
- Invalidate restored sessions and stale authorization grants under the security policy. Keep email and payments disabled until replay and duplicate suppression have been checked. Promote a single writer set, enable a restricted canary, then workers and inbound traffic. Monitor queues, prepared transactions and authorization errors. Record measured recovery time, data-loss interval and reconciliation exceptions. If checks fail, isolate the target and recover again from a known-good set.

## What is automated

`DatabaseModelTest` uses disposable PostgreSQL 17 with Testcontainers. It performs a custom-format dump and a restore into a new database in the same cluster, compares structural metadata, checks reference data and a sealed file, and verifies the audit guard. The test reuses cluster roles. It does not certify cross-region failover, WAL recovery, independent key restoration, power-loss recovery or recovery objectives.
