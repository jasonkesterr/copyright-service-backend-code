revoke all on schema registration from public;

create table registration.registration (
  id varchar(255) primary key,
  revision bigint not null,
  created_at timestamptz not null,
  owner_id varchar(255) not null,
  reference_number varchar(255) unique,
  title varchar(500) not null,
  category varchar(30) not null check(category::text in ('LITERARY','MUSIC','SOFTWARE','FILM_VIDEO','ARTISTIC','OTHER')),
  description text,
  creation_date date not null,
  status varchar(40) not null check(status::text in ('DRAFT','PENDING_PAYMENT','PROCESSING','ACTIVE','EXPIRING_SOON','EXPIRED','TRANSFER_PENDING','QUARANTINED','CANCELLED','ARCHIVED_PURGED')),
  current_version_number integer not null check(current_version_number>0),
  original_registered_at timestamptz,
  expires_at timestamptz,
  frozen_by varchar(255),
  transfer_id varchar(255),
  prior_status varchar(40)
);

create table registration.registration_version (
  id varchar(255) primary key,
  revision bigint not null,
  created_at timestamptz not null,
  registration_id varchar(255) not null,
  version_number integer not null check(version_number>0),
  status varchar(30) not null check(status::text in ('DRAFT','PROCESSING','SEALED','QUARANTINED','CANCELLED')),
  revision_notes text,
  deposited_at timestamptz,
  manifest_sha256 varchar(64),
  manifest_sha512 varchar(128),
  timestamp_token_ref varchar(255)
);

create table registration.request_idempotency (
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

create table registration.outbox_message (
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

create table registration.inbox_message (
  event_id uuid primary key,
  producer varchar(40) not null,
  event_type varchar(80) not null,
  received_at timestamptz not null default now()
);

create table registration.work_category (
  code varchar(30) primary key
);

create table registration.work_author (
  registration_id varchar(255) not null,
  position integer not null check(position>=0),
  full_name varchar(200) not null,
  role varchar(100) not null,
  country varchar(2) not null check(country ~ '^[A-Z]{2}$'),
  is_primary_claimant boolean not null,
  primary key(registration_id,position)
);

create table registration.certificate_summary (
  registration_id varchar(255) not null,
  position integer not null check(position>=0),
  certificate_code varchar(100) not null,
  version_number integer not null,
  issued_at timestamptz not null,
  status varchar(40) not null,
  url text not null,
  primary key(registration_id,position)
);

create table registration.ownership_history (
  registration_id varchar(255) not null,
  position integer not null check(position>=0),
  transfer_id varchar(255) not null,
  registration_id_copy varchar(255) not null check(registration_id_copy = registration_id),
  transfer_type varchar(30) not null,
  status varchar(40) not null,
  to_name varchar(200),
  to_email varchar(254),
  created_at timestamptz not null,
  completed_at timestamptz,
  primary key(registration_id,position)
);

create table registration.former_owner (
  registration_id varchar(255) not null,
  position integer not null check(position>=0),
  subject varchar(255) not null,
  primary key(registration_id,position)
);

create table registration.renewal (
  registration_id varchar(255) not null,
  position integer not null check(position>=0),
  order_item_id varchar(255) not null unique,
  applied_at timestamptz not null default now(),
  primary key(registration_id,position)
);

create table registration.version_file (
  version_id varchar(255) not null,
  position integer not null check(position>=0),
  id varchar(255) not null,
  file_name varchar(255) not null,
  mime_type varchar(150) not null,
  byte_size bigint not null check(byte_size>0),
  sha256 varchar(64),
  sha512 varchar(128),
  status varchar(24) not null check(status::text in ('STAGED','CLEAN','SEALED','QUARANTINED')),
  bucket text not null,
  key text not null,
  storage_version text not null,
  primary key(version_id,position)
);
