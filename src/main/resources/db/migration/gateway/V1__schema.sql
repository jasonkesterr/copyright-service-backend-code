revoke all on schema gateway from public;

create table gateway.rate_limit (
  bucket varchar(64) primary key,
  started_at timestamptz not null,
  hits integer not null
);

create table gateway.spring_session (
  primary_id char(36) not null,
  session_id char(36) not null,
  creation_time bigint not null,
  last_access_time bigint not null,
  max_inactive_interval int not null,
  expiry_time bigint not null,
  principal_name varchar(100)
);

create table gateway.spring_session_attributes (
  session_primary_id char(36) not null,
  attribute_name varchar(200) not null,
  attribute_bytes bytea not null
);
