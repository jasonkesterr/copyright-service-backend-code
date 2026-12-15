alter table payment.payment_attempt add foreign key(intent_id) references payment.payment_intent;
alter table payment.refund add foreign key(intent_id) references payment.payment_intent;
alter table payment.payment_webhook_inbox add check (status::text in ('RECEIVED','PROCESSED','IGNORED'));
