alter table upload.transfer_evidence_draft add check (revision >= 0);
alter table upload.upload_session add check (revision >= 0);
alter table upload.upload_session add check (client_sha256 ~ '^[0-9a-f]{64}$');
alter table upload.upload_session add check (sha256 ~ '^[0-9a-f]{64}$');
alter table upload.upload_session add check (sha512 ~ '^[0-9a-f]{128}$');
alter table upload.upload_part add foreign key(upload_id) references upload.upload_session;
alter table upload.upload_session add check (part_size_bytes>0 and status::text in ('UPLOADING','STAGED','CLEAN','QUARANTINED','ABORTED','REMOVED','EXPIRED'));
alter table upload.upload_session add check(status<>'CLEAN' or (sha256 is not null and sha512 is not null and storage_version is not null));
