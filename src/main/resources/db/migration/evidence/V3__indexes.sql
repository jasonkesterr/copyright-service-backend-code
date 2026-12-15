create index owned_certificates on evidence.evidence_certificate(registration_id,owner_id,issued_at desc);
create index request_expiry on evidence.request_idempotency(created_at);
create index message_delivery on evidence.outbox_message(available_at,created_at,event_id) where delivered_at is null;
create index message_received on evidence.inbox_message(received_at);
