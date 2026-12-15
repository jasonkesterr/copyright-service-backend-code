create table pending_address (
    subject varchar(255) primary key,
    encrypted text not null,
    created_at timestamptz not null default now()
);
create index pending_address_expiry on pending_address(created_at);
