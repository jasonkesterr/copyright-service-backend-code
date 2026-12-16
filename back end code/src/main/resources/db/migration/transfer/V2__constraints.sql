alter table transfer.ownership_transfer add check(reviewer_id is null or reviewer_id<>initiator_id);
alter table transfer.ownership_transfer add check(transfer_type<>'INHERITANCE' or evidence_upload_id is not null);
alter table transfer.ownership_transfer add check (revision >= 0);
alter table transfer.ownership_transfer add check(status::text in ('PENDING_PAYMENT','PENDING_ADMIN_REVIEW','APPROVED','REJECTED','PENDING_ACCEPTANCE','COMPLETED','CANCELLED','EXPIRED'));
alter table transfer.transfer_transition add foreign key(transfer_id) references transfer.ownership_transfer;
create function transfer.capture_transition() returns trigger language plpgsql set search_path = pg_catalog as $$
begin
  insert into transfer.transfer_transition(transfer_id,revision,status,reviewer_id,invitation_expires_at)
  values(new.id,new.revision,new.status,new.reviewer_id,new.invitation_expires_at);
  return new;
end $$;
create trigger transition_log after insert or update on transfer.ownership_transfer
for each row execute function transfer.capture_transition();
