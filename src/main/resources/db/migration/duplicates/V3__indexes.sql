create index order_grants on duplicates.download_grant(order_id,owner_id);
create index active_claims on duplicates.download_claim(grant_id,binding,created_at) where consumed_at is null;
create index request_expiry on duplicates.request_idempotency(created_at);
create index message_delivery on duplicates.outbox_message(available_at,created_at,event_id) where delivered_at is null;
create index message_received on duplicates.inbox_message(received_at);
