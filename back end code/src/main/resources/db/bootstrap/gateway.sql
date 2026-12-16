-- Run only with a database provisioning identity.
do $provision$
declare role_name text;
begin
  if to_regclass('public.flyway_schema_history') is not null
     or to_regclass('public.account_profile') is not null
     or to_regclass('public.registration') is not null then
    raise exception 'Legacy database detected. Use a fresh database.';
  end if;
  foreach role_name in array array['ukcs_gateway_owner','ukcs_gateway_app','ukcs_gateway_reader'] loop
    if not exists (select from pg_roles where rolname=role_name) then
      execute format('create role %I nologin',role_name);
    elsif exists (select from pg_roles where rolname=role_name and
        (rolsuper or rolcreaterole or rolcreatedb or rolcanlogin or rolbypassrls)) then
      raise exception 'Unsafe existing role: %',role_name;
    end if;
  end loop;
  if exists(select from pg_namespace where nspname='gateway' and nspowner <> 'ukcs_gateway_owner'::regrole) then
    raise exception 'Unexpected gateway schema owner';
  end if;
end
$provision$;
create schema if not exists gateway authorization ukcs_gateway_owner;
revoke create on schema public from public;
