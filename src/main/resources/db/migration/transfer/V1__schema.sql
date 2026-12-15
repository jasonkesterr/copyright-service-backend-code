revoke all on schema transfer from public;

create table transfer.ownership_transfer (
  id varchar(255) primary key,
  revision bigint not null,
  created_at timestamptz not null,
  registration_id varchar(255) not null,
  initiator_id varchar(255) not null,
  transfer_type varchar(30) not null check(transfer_type::text in ('STANDARD','INHERITANCE')),
  status varchar(40) not null,
  to_name varchar(200) not null,
  to_email varchar(254) not null,
  reason text not null,
  evidence_upload_id varchar(255),
  to_organization varchar(200),
  to_address jsonb,
  reviewer_id varchar(255),
  compliance_notes text,
  paid boolean not null,
  order_id varchar(255),
  invitation_hash varchar(64),
  invitation_expires_at timestamptz,
  last_invitation_at timestamptz,
  completed_at timestamptz,
  prior_status varchar(40)
);

create table transfer.request_idempotency (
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

create table transfer.outbox_message (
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

create table transfer.inbox_message (
  event_id uuid primary key,
  producer varchar(40) not null,
  event_type varchar(80) not null,
  received_at timestamptz not null default now()
);

create table transfer.transfer_transition (
  id uuid primary key default gen_random_uuid(),
  transfer_id varchar(255) not null,
  revision bigint not null,
  status varchar(40) not null,
  reviewer_id varchar(255),
  invitation_expires_at timestamptz,
  recorded_at timestamptz not null default now(),
  unique(transfer_id,revision)
);
