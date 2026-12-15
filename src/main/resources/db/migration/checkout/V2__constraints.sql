alter table checkout.checkout_quote add check (revision >= 0);
alter table checkout.quote_line add foreign key(quote_id) references checkout.checkout_quote;
alter table checkout.quote_line add foreign key(item_type) references checkout.product;
alter table checkout.quote_line add check ((item_type='NEW_REGISTRATION')=(term_years is not null));
alter table checkout.quote_line add check ((item_type='RENEWAL')=(extension_years is not null));
alter table checkout.quote_line add check ((item_type='STANDARD_TRANSFER')=(transfer_id is not null));
alter table checkout.quote_line add check (item_type::text not in ('NEW_REGISTRATION','REGISTRATION_UPDATE') or version_id is not null);
alter table checkout.quote_line add check (quantity=1 or item_type::text in ('PAPER_CERTIFICATE','NOTICE_LABELS_SHEET','DUPLICATE_WORK_CD','DUPLICATE_WORK_USB'));
