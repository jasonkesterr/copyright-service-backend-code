package com.copyrightsuk.copyright.fulfillment.infrastructure.persistence;

import com.copyrightsuk.copyright.orders.OrderEvents;
import java.sql.Timestamp;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ShipmentLedger {
  private final JdbcTemplate db;

  public ShipmentLedger(@Qualifier("fulfillmentJdbc") JdbcTemplate db) {
    this.db = db;
  }

  @EventListener
  @Transactional(propagation = Propagation.MANDATORY)
  public void dispatched(OrderEvents.Dispatch event) {
    UUID id = UUID.randomUUID();
    db.update(
        """
        insert into fulfillment.shipment(id,order_id,courier,tracking_number,dispatched_at,
            verification_ref,operator_id) values(?,?,?,?,?,?,?)
        """,
        id,
        event.orderId(),
        event.courier(),
        event.tracking(),
        Timestamp.from(event.at()),
        event.verification(),
        event.operator());
    for (String item : event.itemIds())
      db.update("insert into fulfillment.shipment_item(shipment_id,item_id) values(?,?)", id, item);
  }
}
