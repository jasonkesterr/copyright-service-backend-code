revoke all on schema operations from public;

create table operations.durable_job (
  id varchar(255) primary key,
  job_type varchar(80) not null,
  dedup_key text unique not null,
  payload jsonb not null,
  status varchar(20) check(status::text in ('QUEUED','RUNNING','COMPLETED','FAILED')) not null,
  attempts int not null check(attempts>=0),
  available_at timestamptz not null,
  created_at timestamptz not null,
  lease_token varchar(64),
  lease_until timestamptz,
  failure_code text,
  completed_at timestamptz
);

create table operations.event_outbox (
  id varchar(255) primary key,
  job_id varchar(255) not null unique,
  event_type varchar(80) not null,
  created_at timestamptz not null,
  delivered_at timestamptz
);

create table operations.request_idempotency (
  actor_id varchar(255) not null,
  operation text not null,
  idempotency_key varchar(36) not null,
  request_hash varchar(64) not null,
  response_status integer check (response_status between 100 and 599),
  response_body text,
  response_etag text,
  created_at timestamptz not null default now(),
  primary key(actor_id,operation,idempotency_key)
);

create table operations.outbox_message (
  event_id uuid primary key,
  destination varchar(40) not null,
  event_type varchar(80) not null,
  dedup_key text not null unique,
  payload jsonb not null,
  created_at timestamptz not null default now(),
  available_at timestamptz not null default now(),
  lease_until timestamptz,
  lease_token uuid,
  attempts int not null default 0 check(attempts>=0),
  delivered_at timestamptz,
  failure_code varchar(100)
);

create table operations.inbox_message (
  event_id uuid primary key,
  producer varchar(40) not null,
  event_type varchar(80) not null,
  received_at timestamptz not null default now()
);
