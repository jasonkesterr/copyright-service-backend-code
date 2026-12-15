grant usage on schema gateway to ukcs_gateway_app, ukcs_gateway_reader;
grant select, insert, update, delete on gateway.rate_limit to ukcs_gateway_app;
grant select on gateway.rate_limit to ukcs_gateway_reader;
grant select, insert, update, delete on gateway.spring_session to ukcs_gateway_app;
grant select, insert, update, delete on gateway.spring_session_attributes to ukcs_gateway_app;
revoke execute on all functions in schema gateway from public;
