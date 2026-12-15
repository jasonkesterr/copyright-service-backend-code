revoke all on schema payment from public;

create table payment.payment_webhook_inbox (
  event_id varchar(200) primary key,
  event_type text not null,
  intent_id text,
  order_id text,
  received_at timestamptz not null,
  status varchar(30) not null,
  processed_at timestamptz
);

create table payment.request_idempotency (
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

create table payment.outbox_message (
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

create table payment.inbox_message (
  event_id uuid primary key,
  producer varchar(40) not null,
  event_type varchar(80) not null,
  received_at timestamptz not null default now()
);

create table payment.payment_intent (
  id varchar(255) primary key,
  order_id varchar(255) unique not null,
  amount_pence bigint not null check(amount_pence>=0),
  currency varchar(3) not null check(currency='GBP'),
  status varchar(60) not null,
  settled_at timestamptz,
  revision bigint not null default 0,
  updated_at timestamptz not null default now()
);

create table payment.payment_attempt (
  id uuid primary key default gen_random_uuid(),
  intent_id varchar(255) not null,
  operation varchar(30) not null,
  status varchar(60) not null,
  observed_at timestamptz not null default now()
);

create table payment.refund (
  id varchar(255) primary key,
  intent_id varchar(255) not null,
  amount_pence bigint not null check(amount_pence>0),
  confirmed_at timestamptz not null default now()
);
