create index request_expiry on checkout.request_idempotency(created_at);
create index message_delivery on checkout.outbox_message(available_at,created_at,event_id) where delivered_at is null;
create index message_received on checkout.inbox_message(received_at);
create index quote_expiry on checkout.checkout_quote(expires_at);
