create function audit.prevent_mutation() returns trigger language plpgsql set search_path = pg_catalog as $$
begin raise exception 'Immutable record' using errcode='23514'; end $$;
create trigger immutable_audit_event before update or delete on audit.audit_event for each row execute function audit.prevent_mutation();
