revoke all on schema checkout from public;

create table checkout.checkout_quote (
  id varchar(255) primary key,
  revision bigint not null,
  created_at timestamptz not null,
  owner_id varchar(255) not null,
  expires_at timestamptz not null,
  snapshot jsonb not null
);

create table checkout.request_idempotency (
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

create table checkout.outbox_message (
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

create table checkout.inbox_message (
  event_id uuid primary key,
  producer varchar(40) not null,
  event_type varchar(80) not null,
  received_at timestamptz not null default now()
);

create table checkout.product (
  code varchar(50) primary key,
  physical boolean not null
);

create table checkout.quote_line (
  quote_id varchar(255) not null,
  position integer not null check(position>=0),
  item_type varchar(50) not null,
  registration_id varchar(255) not null,
  version_id varchar(255),
  transfer_id varchar(255),
  quantity int not null check(quantity between 1 and 100),
  term_years int check(term_years in (5,10)),
  extension_years int check(extension_years in (5,10)),
  unit_price_pence bigint not null check(unit_price_pence>=0),
  tax_pence bigint not null check(tax_pence>=0),
  primary key(quote_id,position)
);
