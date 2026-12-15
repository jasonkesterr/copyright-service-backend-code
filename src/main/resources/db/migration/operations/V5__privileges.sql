grant usage on schema operations to ukcs_operations_app, ukcs_operations_reader;
grant select, insert, update, delete on operations.durable_job to ukcs_operations_app;
grant select, insert, update, delete on operations.event_outbox to ukcs_operations_app;
grant select on operations.event_outbox to ukcs_operations_reader;
grant select, insert, update, delete on operations.request_idempotency to ukcs_operations_app;
grant select, insert, update, delete on operations.outbox_message to ukcs_operations_app;
grant select, insert on operations.inbox_message to ukcs_operations_app;
grant select on operations.inbox_message to ukcs_operations_reader;
revoke execute on all functions in schema operations from public;
