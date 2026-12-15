create table account_profile (
 id varchar(255) primary key, revision bigint not null, created_at timestamptz not null, email varchar(254) not null, email_verified boolean not null check(email_verified),
 name varchar(200) not null, organization varchar(200), phone varchar(50), shipping_address jsonb, billing_address jsonb
);
create table audit_event (
 id varchar(255) primary key, actor_id varchar(255), action varchar(100) not null, resource_id varchar(255) not null,
 occurred_at timestamptz not null, request_id varchar(100) not null, outcome varchar(80) not null
);
create index audit_resource_time on audit_event(resource_id,occurred_at desc);
create index audit_time on audit_event(occurred_at desc,id);
create function prevent_mutation() returns trigger language plpgsql as $$
begin raise exception 'Immutable record'; end $$;
create trigger immutable_audit before update or delete on audit_event for each row execute function prevent_mutation();
create table request_idempotency (
 actor_id varchar(255) not null, operation text not null, idempotency_key varchar(36) not null,
 request_hash varchar(64) not null, response_status integer, response_body text, response_etag text, created_at timestamptz not null default now(),
 primary key(actor_id,operation,idempotency_key)
);
create index request_expiry on request_idempotency(created_at);
create table durable_job (
 id varchar(255) primary key, job_type varchar(80) not null, dedup_key text unique not null, payload jsonb not null,
 status varchar(20) check(status in ('QUEUED','RUNNING','COMPLETED','FAILED')) not null, attempts int not null check(attempts>=0),
 available_at timestamptz not null, created_at timestamptz not null, lease_token varchar(64), lease_until timestamptz,
 failure_code text, completed_at timestamptz
);
create index job_ready on durable_job(status,available_at,lease_until);
create table event_outbox (id varchar(255) primary key, job_id varchar(255) not null unique references durable_job,
 event_type varchar(80) not null, created_at timestamptz not null, delivered_at timestamptz);
create table registration (
 id varchar(255) primary key, revision bigint not null, created_at timestamptz not null, owner_id varchar(255) not null, reference_number varchar(255) unique, title varchar(500) not null,
 category varchar(30) not null check(category in ('LITERARY','MUSIC','SOFTWARE','FILM_VIDEO','ARTISTIC','OTHER')),
 description text, creation_date date not null, authors jsonb not null check(jsonb_array_length(authors)>0),
 status varchar(40) not null check(status in ('DRAFT','PENDING_PAYMENT','PROCESSING','ACTIVE','EXPIRING_SOON','EXPIRED','TRANSFER_PENDING','QUARANTINED','CANCELLED','ARCHIVED_PURGED')),
 current_version_number integer not null check(current_version_number>0), original_registered_at timestamptz, expires_at timestamptz,
 frozen_by varchar(255), transfer_id varchar(255), prior_status varchar(40),
 certificates jsonb not null, transfer_history jsonb not null, former_owners jsonb not null, applied_renewals jsonb not null
);
create index registration_owner on registration(owner_id,created_at desc,id);
create index registration_expiry on registration(status,expires_at);
create table registration_version (
 id varchar(255) primary key, revision bigint not null, created_at timestamptz not null,registration_id varchar(255) not null references registration,version_number integer not null check(version_number>0),
 status varchar(30) not null check(status in ('DRAFT','PROCESSING','SEALED','QUARANTINED','CANCELLED')), revision_notes text,
 deposited_at timestamptz,manifest_sha256 varchar(64),manifest_sha512 varchar(128),timestamp_token_ref varchar(255),files jsonb not null,
 unique(registration_id,version_number), check(status<>'SEALED' or (manifest_sha256 is not null and manifest_sha512 is not null and timestamp_token_ref is not null and deposited_at is not null))
);
create trigger immutable_version before update or delete on registration_version for each row when (old.status='SEALED') execute function prevent_mutation();
create table upload_quota (owner_id varchar(255) primary key,reserved_bytes bigint not null check(reserved_bytes>=0));
create table transfer_evidence_draft (id varchar(255) primary key, revision bigint not null, created_at timestamptz not null,owner_id varchar(255) not null,registration_id varchar(255) not null references registration,status varchar(30) not null);
create table upload_session (
 id varchar(255) primary key, revision bigint not null, created_at timestamptz not null,owner_id varchar(255) not null,target_type varchar(40) not null check(target_type in ('REGISTRATION_VERSION','TRANSFER_EVIDENCE')),
 target_id varchar(255) not null,registration_id varchar(255) not null references registration,file_name varchar(255) not null,mime_type varchar(150) not null,
 byte_size bigint not null check(byte_size>0), client_sha256 varchar(64) not null,sha256 varchar(64),sha512 varchar(128),status varchar(40) not null,
 storage_key text unique not null,provider_upload_id text not null,storage_version text,expires_at timestamptz not null,
 part_size_bytes bigint not null,verification_lease timestamptz,reservation_released boolean not null
);
create index upload_work on upload_session(status,expires_at,verification_lease);
create index upload_target on upload_session(target_id,owner_id);
create table checkout_quote (id varchar(255) primary key, revision bigint not null, created_at timestamptz not null,owner_id varchar(255) not null,expires_at timestamptz not null,snapshot jsonb not null);
create table customer_order (
 id varchar(255) primary key, revision bigint not null, created_at timestamptz not null,owner_id varchar(255) not null,order_number varchar(255) unique not null,status varchar(40) not null,
 subtotal_pence bigint not null check(subtotal_pence>=0),shipping_pence bigint not null check(shipping_pence>=0),tax_pence bigint not null check(tax_pence>=0),
 total_pence bigint not null check(total_pence=subtotal_pence+shipping_pence+tax_pence),currency varchar(3) not null check(currency='GBP'),shipping_address jsonb,
 payment_intent_id varchar(255) unique,payment_status varchar(50) not null,settled_at timestamptz,declaration_version varchar(100) not null,
 declaration_accepted_at timestamptz not null,courier varchar(100),tracking_number varchar(200),dispatched_at timestamptz,verification_ref varchar(200)
);
create index order_owner on customer_order(owner_id,created_at desc,id);
create index dispatch_queue on customer_order(status,created_at,id);
create table ownership_transfer (
 id varchar(255) primary key, revision bigint not null, created_at timestamptz not null,registration_id varchar(255) not null references registration,initiator_id varchar(255) not null,
 transfer_type varchar(30) not null check(transfer_type in ('STANDARD','INHERITANCE')),status varchar(40) not null,
 to_name varchar(200) not null,to_email varchar(254) not null,reason text not null,evidence_upload_id varchar(255) references upload_session,
 to_organization varchar(200),to_address jsonb,reviewer_id varchar(255),compliance_notes text,paid boolean not null,order_id varchar(255) references customer_order,
 invitation_hash varchar(64),invitation_expires_at timestamptz,last_invitation_at timestamptz,completed_at timestamptz,prior_status varchar(40),
 check(reviewer_id is null or reviewer_id<>initiator_id),check(transfer_type<>'INHERITANCE' or evidence_upload_id is not null)
);
create unique index transfer_lock on ownership_transfer(registration_id) where status in ('PENDING_PAYMENT','PENDING_ADMIN_REVIEW','APPROVED','PENDING_ACCEPTANCE');
create index recipients on ownership_transfer(to_email,status);
create index initiators on ownership_transfer(initiator_id,status);
alter table registration add foreign key(frozen_by) references customer_order deferrable initially deferred;
alter table registration add foreign key(transfer_id) references ownership_transfer deferrable initially deferred;
create table order_item (
 id varchar(255) primary key, revision bigint not null, created_at timestamptz not null,order_id varchar(255) not null references customer_order,item_type varchar(50) not null,
 registration_id varchar(255) not null references registration,version_id varchar(255) references registration_version,
 term_years int check(term_years in (5,10)),extension_years int check(extension_years in (5,10)),quantity int not null check(quantity between 1 and 100),
 transfer_id varchar(255) references ownership_transfer,unit_price_pence bigint not null check(unit_price_pence>=0),tax_pence bigint not null check(tax_pence>=0),
 status varchar(40) not null,tracking_number varchar(200),files jsonb not null
);
create index order_lines on order_item(order_id,created_at);
create table payment_webhook_inbox(event_id varchar(200) primary key,event_type text not null,intent_id text,order_id text,received_at timestamptz not null,status varchar(30) not null,processed_at timestamptz);
create table evidence_certificate (
 id varchar(255) primary key, revision bigint not null, created_at timestamptz not null,scope_key varchar(255) unique not null,registration_id varchar(255) not null references registration,
 version_id varchar(255) not null references registration_version,version_number int not null, owner_id varchar(255) not null,reference_number varchar(255) not null,
 code varchar(100) unique not null,status varchar(40) not null,issued_at timestamptz not null,manifest text not null,manifest_sha256 varchar(64) not null,
 manifest_sha512 varchar(128) not null,timestamp_key text not null,timestamp_version text not null,manifest_key text not null,manifest_version text not null,
 certificate_key text not null,certificate_version text not null,bucket varchar(255) not null
);
create index owned_certificates on evidence_certificate(registration_id,owner_id,issued_at desc);
create table download_grant (
 id varchar(255) primary key, revision bigint not null, created_at timestamptz not null,order_id varchar(255) not null references customer_order,item_id varchar(255) unique not null references order_item,owner_id varchar(255) not null,
 registration_id varchar(255) not null references registration,version_id varchar(255) not null references registration_version,expires_at timestamptz not null,
 max_downloads integer not null check(max_downloads>0),download_count integer not null check(download_count between 0 and max_downloads)
);
create index order_grants on download_grant(order_id,owner_id);
create table download_claim (id varchar(255) primary key, revision bigint not null, created_at timestamptz not null,grant_id varchar(255) not null references download_grant,binding varchar(64) not null,expires_at timestamptz not null,consumed_at timestamptz);
create index active_claims on download_claim(grant_id,binding,created_at) where consumed_at is null;
create table privacy_request (id varchar(255) primary key, revision bigint not null, created_at timestamptz not null,owner_id varchar(255) not null,kind varchar(20) not null check(kind in ('EXPORT','ERASURE')),status varchar(30) not null,encrypted_reason text,storage_key text,storage_version text,expires_at timestamptz);
create unique index pending_privacy on privacy_request(owner_id,kind) where status='QUEUED';
create table rate_limit (bucket varchar(64) primary key,started_at timestamptz not null,hits integer not null);
