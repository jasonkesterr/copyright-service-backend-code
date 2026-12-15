grant usage on schema privacy to ukcs_privacy_app, ukcs_privacy_reader;
grant select, insert, update, delete on privacy.privacy_request to ukcs_privacy_app;
grant select on privacy.privacy_request to ukcs_privacy_reader;
grant select, insert, update, delete on privacy.request_idempotency to ukcs_privacy_app;
grant select, insert, update, delete on privacy.outbox_message to ukcs_privacy_app;
grant select, insert on privacy.inbox_message to ukcs_privacy_app;
grant select on privacy.inbox_message to ukcs_privacy_reader;
revoke execute on all functions in schema privacy from public;
