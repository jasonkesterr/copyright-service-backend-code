revoke all on schema audit from public;

create table audit.audit_event (
  id varchar(255) primary key,
  actor_id varchar(255),
  action varchar(100) not null,
  resource_id varchar(255) not null,
  occurred_at timestamptz not null,
  request_id varchar(100) not null,
  outcome varchar(80) not null
);

create table audit.inbox_message (
  event_id uuid primary key,
  producer varchar(40) not null,
  event_type varchar(80) not null,
  received_at timestamptz not null default now()
);
