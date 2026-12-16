alter table registration.registration add check (revision >= 0);
alter table registration.registration_version add foreign key (registration_id) references registration.registration;
alter table registration.registration_version add unique(registration_id,version_number);
alter table registration.registration_version add check(status<>'SEALED' or (manifest_sha256 is not null and manifest_sha512 is not null and timestamp_token_ref is not null and deposited_at is not null));
alter table registration.registration_version add check (revision >= 0);
alter table registration.registration add foreign key(category) references registration.work_category;
alter table registration.registration add foreign key(id,current_version_number) references registration.registration_version(registration_id,version_number) deferrable initially deferred;
alter table registration.registration add check (btrim(title) <> '' and (expires_at is null or expires_at > original_registered_at));
alter table registration.work_author add foreign key (registration_id) references registration.registration;
alter table registration.certificate_summary add foreign key (registration_id) references registration.registration;
alter table registration.certificate_summary add foreign key(registration_id,version_number) references registration.registration_version(registration_id,version_number);
alter table registration.ownership_history add foreign key (registration_id) references registration.registration;
alter table registration.former_owner add foreign key (registration_id) references registration.registration;
alter table registration.renewal add foreign key (registration_id) references registration.registration;
alter table registration.version_file add foreign key (version_id) references registration.registration_version;
alter table registration.version_file add check(status::text not in ('CLEAN','SEALED') or (sha256 is not null and sha512 is not null));
alter table registration.version_file add unique(version_id,id) deferrable initially deferred;
alter table registration.version_file add check (sha256 ~ '^[0-9a-f]{64}$');
alter table registration.version_file add check (sha512 ~ '^[0-9a-f]{128}$');
alter table registration.registration_version add check (manifest_sha256 ~ '^[0-9a-f]{64}$');
alter table registration.registration_version add check (manifest_sha512 ~ '^[0-9a-f]{128}$');
create function registration.prevent_mutation() returns trigger language plpgsql set search_path = pg_catalog as $$
begin raise exception 'Immutable record' using errcode='23514'; end $$;
create trigger immutable_registration_version before update or delete on registration.registration_version for each row when (old.status='SEALED') execute function registration.prevent_mutation();
create function registration.guard_file() returns trigger language plpgsql set search_path = pg_catalog as $$
begin
  -- Lock even a draft parent so a concurrent seal cannot pass the file checks first.
  perform 1 from registration.registration_version where id in (old.version_id,new.version_id)
    order by id for update;
  if exists (select 1 from registration.registration_version where
      id in (old.version_id,new.version_id) and status = 'SEALED')
  then raise exception 'Sealed file' using errcode='23514'; end if;
  if tg_op='DELETE' then return old; end if;
  return new;
end $$;
create trigger immutable_files before insert or update or delete on registration.version_file
for each row execute function registration.guard_file();
create trigger immutable_priority before update of original_registered_at on registration.registration
for each row when (old.original_registered_at is not null and old.original_registered_at is distinct from new.original_registered_at)
execute function registration.prevent_mutation();
create function registration.validate_version() returns trigger language plpgsql set search_path = pg_catalog as $$
begin
  if new.status='SEALED' and (not exists (select 1 from registration.version_file where version_id=new.id)
     or exists (select 1 from registration.version_file where version_id=new.id and status <> 'SEALED'))
  then raise exception 'Unverified deposit' using errcode='23514'; end if;
  return new;
end $$;
create trigger validate_version before insert or update on registration.registration_version
for each row execute function registration.validate_version();
