create index pending_address_expiry on account.pending_address(created_at);
create index request_expiry on account.request_idempotency(created_at);
create index message_delivery on account.outbox_message(available_at,created_at,event_id) where delivered_at is null;
create index message_received on account.inbox_message(received_at);
