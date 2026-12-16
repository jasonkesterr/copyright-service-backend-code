create index order_owner on orders.customer_order(owner_id,created_at desc,id);
create index dispatch_queue on orders.customer_order(status,created_at,id);
create index order_lines on orders.order_item(order_id,created_at);
create index request_expiry on orders.request_idempotency(created_at);
create index message_delivery on orders.outbox_message(available_at,created_at,event_id) where delivered_at is null;
create index message_received on orders.inbox_message(received_at);
create index order_registration on orders.order_item(registration_id,order_id);
