grant usage on schema evidence to ukcs_evidence_app, ukcs_evidence_reader;
grant select, insert, update(status,revision) on evidence.evidence_certificate to ukcs_evidence_app;
grant select on evidence.evidence_certificate to ukcs_evidence_reader;
grant select, insert, update, delete on evidence.request_idempotency to ukcs_evidence_app;
grant select, insert, update, delete on evidence.outbox_message to ukcs_evidence_app;
grant select, insert on evidence.inbox_message to ukcs_evidence_app;
grant select on evidence.inbox_message to ukcs_evidence_reader;
revoke execute on all functions in schema evidence from public;
