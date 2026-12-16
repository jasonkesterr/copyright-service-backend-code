revoke all on schema fulfillment from public;

create table fulfillment.request_idempotency (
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

create table fulfillment.outbox_message (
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

create table fulfillment.inbox_message (
  event_id uuid primary key,
  producer varchar(40) not null,
  event_type varchar(80) not null,
  received_at timestamptz not null default now()
);

create table fulfillment.shipment (
  id uuid primary key default gen_random_uuid(),
  order_id varchar(255) not null unique,
  courier varchar(100) not null,
  tracking_number varchar(200) not null,
  dispatched_at timestamptz not null,
  verification_ref varchar(200),
  operator_id varchar(255) not null
);

create table fulfillment.shipment_item (
  shipment_id uuid not null,
  item_id varchar(255) not null unique,
  primary key(shipment_id,item_id)
);
