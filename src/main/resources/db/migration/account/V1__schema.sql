revoke all on schema account from public;

create table account.account_profile (
  id varchar(255) primary key,
  revision bigint not null,
  created_at timestamptz not null,
  email varchar(254) not null,
  email_verified boolean not null check(email_verified),
  name varchar(200) not null,
  organization varchar(200),
  phone varchar(50)
);

create table account.pending_address (
  subject varchar(255) primary key,
  encrypted text not null,
  created_at timestamptz not null default now()
);

create table account.request_idempotency (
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

create table account.outbox_message (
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

create table account.inbox_message (
  event_id uuid primary key,
  producer varchar(40) not null,
  event_type varchar(80) not null,
  received_at timestamptz not null default now()
);

create table account.profile_address (
  profile_id varchar(255) not null,
  purpose varchar(10) not null check(purpose::text in ('SHIPPING','BILLING')),
  line1 varchar(200) not null,
  line2 varchar(200),
  city varchar(100) not null,
  region varchar(100),
  postal_code varchar(20) not null,
  country_code varchar(2) not null check(country_code ~ '^[A-Z]{2}$'),
  primary key(profile_id,purpose)
);
