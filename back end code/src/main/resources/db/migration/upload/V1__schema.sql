revoke all on schema upload from public;

create table upload.upload_quota (
  owner_id varchar(255) primary key,
  reserved_bytes bigint not null check(reserved_bytes>=0)
);

create table upload.transfer_evidence_draft (
  id varchar(255) primary key,
  revision bigint not null,
  created_at timestamptz not null,
  owner_id varchar(255) not null,
  registration_id varchar(255) not null,
  status varchar(30) not null
);

create table upload.upload_session (
  id varchar(255) primary key,
  revision bigint not null,
  created_at timestamptz not null,
  owner_id varchar(255) not null,
  target_type varchar(40) not null check(target_type::text in ('REGISTRATION_VERSION','TRANSFER_EVIDENCE')),
  target_id varchar(255) not null,
  registration_id varchar(255) not null,
  file_name varchar(255) not null,
  mime_type varchar(150) not null,
  byte_size bigint not null check(byte_size>0),
  client_sha256 varchar(64) not null,
  sha256 varchar(64),
  sha512 varchar(128),
  status varchar(40) not null,
  storage_key text unique not null,
  provider_upload_id text not null,
  storage_version text,
  expires_at timestamptz not null,
  part_size_bytes bigint not null,
  verification_lease timestamptz,
  reservation_released boolean not null
);

create table upload.request_idempotency (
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

create table upload.outbox_message (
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

create table upload.inbox_message (
  event_id uuid primary key,
  producer varchar(40) not null,
  event_type varchar(80) not null,
  received_at timestamptz not null default now()
);

create table upload.upload_part (
  upload_id varchar(255) not null,
  part_number integer not null check(part_number between 1 and 10000),
  etag text not null,
  primary key(upload_id,part_number)
);
