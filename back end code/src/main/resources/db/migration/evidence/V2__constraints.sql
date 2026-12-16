alter table evidence.evidence_certificate add check (revision >= 0);
alter table evidence.evidence_certificate add check (manifest_sha256 ~ '^[0-9a-f]{64}$');
alter table evidence.evidence_certificate add check (manifest_sha512 ~ '^[0-9a-f]{128}$');
alter table evidence.evidence_certificate add check(status::text in ('VALID','SUPERSEDED','REVOKED') and version_number>0);
