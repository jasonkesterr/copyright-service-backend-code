revoke all on schema orders from public;

create table orders.customer_order (
  id varchar(255) primary key,
  revision bigint not null,
  created_at timestamptz not null,
  owner_id varchar(255) not null,
  order_number varchar(255) unique not null,
  status varchar(40) not null,
  subtotal_pence bigint not null check(subtotal_pence>=0),
  shipping_pence bigint not null check(shipping_pence>=0),
  tax_pence bigint not null check(tax_pence>=0),
  total_pence bigint not null check(total_pence=subtotal_pence+shipping_pence+tax_pence),
  currency varchar(3) not null check(currency='GBP'),
  shipping_address jsonb,
  payment_intent_id varchar(255) unique,
  payment_status varchar(50) not null,
  settled_at timestamptz,
  declaration_version varchar(100) not null,
  declaration_accepted_at timestamptz not null,
  courier varchar(100),
  tracking_number varchar(200),
  dispatched_at timestamptz,
  verification_ref varchar(200)
);

create table orders.order_item (
  id varchar(255) primary key,
  revision bigint not null,
  created_at timestamptz not null,
  order_id varchar(255) not null,
  item_type varchar(50) not null,
  registration_id varchar(255) not null,
  version_id varchar(255),
  term_years int check(term_years in (5,10)),
  extension_years int check(extension_years in (5,10)),
  quantity int not null check(quantity between 1 and 100),
  transfer_id varchar(255),
  unit_price_pence bigint not null check(unit_price_pence>=0),
  tax_pence bigint not null check(tax_pence>=0),
  status varchar(40) not null,
  tracking_number varchar(200)
);

create table orders.request_idempotency (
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

create table orders.outbox_message (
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

create table orders.inbox_message (
  event_id uuid primary key,
  producer varchar(40) not null,
  event_type varchar(80) not null,
  received_at timestamptz not null default now()
);

create table orders.order_item_file (
  item_id varchar(255) not null,
  position integer not null check(position>=0),
  id varchar(255) not null,
  file_name varchar(255) not null,
  mime_type varchar(150) not null,
  byte_size bigint not null check(byte_size>0),
  sha256 varchar(64) not null check(sha256 ~ '^[0-9a-f]{64}$'),
  sha512 varchar(128) not null check(sha512 ~ '^[0-9a-f]{128}$'),
  status varchar(24) not null check(status::text in ('CLEAN','SEALED')),
  bucket text not null,
  key text not null,
  storage_version text not null,
  primary key(item_id,position),
  unique(item_id,id)
);
