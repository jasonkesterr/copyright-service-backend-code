create index request_expiry on payment.request_idempotency(created_at);
create index message_delivery on payment.outbox_message(available_at,created_at,event_id) where delivered_at is null;
create index message_received on payment.inbox_message(received_at);
create index payment_attempt_by_intent on payment.payment_attempt(intent_id);
create index refund_by_intent on payment.refund(intent_id);
create index pending_webhooks on payment.payment_webhook_inbox(received_at) where status='RECEIVED';
