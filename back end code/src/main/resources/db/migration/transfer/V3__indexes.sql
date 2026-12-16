create unique index transfer_lock on transfer.ownership_transfer(registration_id) where status::text in ('PENDING_PAYMENT','PENDING_ADMIN_REVIEW','APPROVED','PENDING_ACCEPTANCE');
create index recipients on transfer.ownership_transfer(to_email,status);
create index initiators on transfer.ownership_transfer(initiator_id,status);
create index request_expiry on transfer.request_idempotency(created_at);
create index message_delivery on transfer.outbox_message(available_at,created_at,event_id) where delivered_at is null;
create index message_received on transfer.inbox_message(received_at);
create index review_queue on transfer.ownership_transfer(status,created_at,id);
