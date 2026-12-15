revoke all on schema duplicates from public;

create table duplicates.download_grant (
  id varchar(255) primary key,
  revision bigint not null,
  created_at timestamptz not null,
  order_id varchar(255) not null,
  item_id varchar(255) unique not null,
  owner_id varchar(255) not null,
  registration_id varchar(255) not null,
  version_id varchar(255) not null,
  expires_at timestamptz not null,
  max_downloads integer not null check(max_downloads>0),
  download_count integer not null check(download_count between 0 and max_downloads)
);

create table duplicates.download_claim (
  id varchar(255) primary key,
  revision bigint not null,
  created_at timestamptz not null,
  grant_id varchar(255) not null,
  binding varchar(64) not null,
  expires_at timestamptz not null,
  consumed_at timestamptz
);

create table duplicates.request_idempotency (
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

create table duplicates.outbox_message (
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

create table duplicates.inbox_message (
  event_id uuid primary key,
  producer varchar(40) not null,
  event_type varchar(80) not null,
  received_at timestamptz not null default now()
);
