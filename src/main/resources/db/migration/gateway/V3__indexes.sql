CREATE UNIQUE INDEX spring_session_IX1 on gateway.spring_session (SESSION_ID);
CREATE INDEX spring_session_IX2 on gateway.spring_session (EXPIRY_TIME);
CREATE INDEX spring_session_IX3 on gateway.spring_session (PRINCIPAL_NAME);
create index rate_expiry on gateway.rate_limit(started_at);
