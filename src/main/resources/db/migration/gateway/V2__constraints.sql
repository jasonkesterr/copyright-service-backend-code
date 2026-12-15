alter table gateway.spring_session add constraint spring_session_pk primary key (primary_id);
alter table gateway.spring_session_attributes add constraint spring_session_attributes_pk primary key (session_primary_id, attribute_name);
alter table gateway.spring_session_attributes add constraint spring_session_attributes_fk foreign key (session_primary_id) references gateway.spring_session(primary_id) on delete cascade;
alter table gateway.rate_limit add check(hits>0);
