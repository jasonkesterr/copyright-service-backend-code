create index job_ready on operations.durable_job(status,available_at,lease_until);
create index request_expiry on operations.request_idempotency(created_at);
create index message_delivery on operations.outbox_message(available_at,created_at,event_id) where delivered_at is null;
create index message_received on operations.inbox_message(received_at);
create index expired_leases on operations.durable_job(lease_until) where status='RUNNING';
