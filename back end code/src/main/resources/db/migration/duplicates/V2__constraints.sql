alter table duplicates.download_grant add check (revision >= 0);
alter table duplicates.download_claim add foreign key (grant_id) references duplicates.download_grant;
alter table duplicates.download_claim add check (revision >= 0);
