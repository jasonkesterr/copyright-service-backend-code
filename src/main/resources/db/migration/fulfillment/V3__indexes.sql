create index request_expiry on fulfillment.request_idempotency(created_at);
create index message_delivery on fulfillment.outbox_message(available_at,created_at,event_id) where delivered_at is null;
create index message_received on fulfillment.inbox_message(received_at);
create index dispatch_tracking on fulfillment.shipment(courier,tracking_number);
