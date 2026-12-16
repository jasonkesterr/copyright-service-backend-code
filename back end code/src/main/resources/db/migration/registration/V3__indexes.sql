create index registration_owner on registration.registration(owner_id,created_at desc,id);
create index registration_expiry on registration.registration(status,expires_at);
create index request_expiry on registration.request_idempotency(created_at);
create index message_delivery on registration.outbox_message(available_at,created_at,event_id) where delivered_at is null;
create index message_received on registration.inbox_message(received_at);
create index version_status on registration.registration_version(registration_id,status,version_number desc);
create index work_freeze on registration.registration(frozen_by) where frozen_by is not null;
create index former_by_subject on registration.former_owner(subject,registration_id);
