revoke all on schema evidence from public;

create table evidence.evidence_certificate (
  id varchar(255) primary key,
  revision bigint not null,
  created_at timestamptz not null,
  scope_key varchar(255) unique not null,
  registration_id varchar(255) not null,
  version_id varchar(255) not null,
  version_number int not null,
  owner_id varchar(255) not null,
  reference_number varchar(255) not null,
  code varchar(100) unique not null,
  status varchar(40) not null,
  issued_at timestamptz not null,
  manifest text not null,
  manifest_sha256 varchar(64) not null,
  manifest_sha512 varchar(128) not null,
  timestamp_key text not null,
  timestamp_version text not null,
  manifest_key text not null,
  manifest_version text not null,
  certificate_key text not null,
  certificate_version text not null,
  bucket varchar(255) not null
);

create table evidence.request_idempotency (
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

create table evidence.outbox_message (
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

create table evidence.inbox_message (
  event_id uuid primary key,
  producer varchar(40) not null,
  event_type varchar(80) not null,
  received_at timestamptz not null default now()
);
