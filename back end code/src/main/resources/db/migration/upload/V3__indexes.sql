create index upload_work on upload.upload_session(status,expires_at,verification_lease);
create index upload_target on upload.upload_session(target_id,owner_id);
create index request_expiry on upload.request_idempotency(created_at);
create index message_delivery on upload.outbox_message(available_at,created_at,event_id) where delivered_at is null;
create index message_received on upload.inbox_message(received_at);
create index scan_candidates on upload.upload_session(created_at,id) where status='STAGED';
create index registration_uploads on upload.upload_session(registration_id,target_type);
create index draft_owner on upload.transfer_evidence_draft(owner_id,registration_id);
