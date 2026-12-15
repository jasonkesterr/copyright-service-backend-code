create unique index pending_privacy on privacy.privacy_request(owner_id,kind) where status='QUEUED';
create index request_expiry on privacy.request_idempotency(created_at);
create index message_delivery on privacy.outbox_message(available_at,created_at,event_id) where delivered_at is null;
create index message_received on privacy.inbox_message(received_at);
create index privacy_expiry on privacy.privacy_request(expires_at) where expires_at is not null;
