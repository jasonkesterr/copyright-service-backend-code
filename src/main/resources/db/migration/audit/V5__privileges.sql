grant usage on schema audit to ukcs_audit_app, ukcs_audit_reader;
grant select, insert on audit.audit_event to ukcs_audit_app;
grant select on audit.audit_event to ukcs_audit_reader;
grant select, insert on audit.inbox_message to ukcs_audit_app;
grant select on audit.inbox_message to ukcs_audit_reader;
revoke execute on all functions in schema audit from public;
