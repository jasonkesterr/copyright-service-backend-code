alter table operations.event_outbox add foreign key (job_id) references operations.durable_job;
