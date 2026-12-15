package com.copyrightsuk.copyright.payment.infrastructure.persistence;

import com.copyrightsuk.copyright.orders.OrderEvents;
import java.sql.Timestamp;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@Transactional(propagation = Propagation.MANDATORY)
public class PaymentLedger {
  private final JdbcTemplate db;

  public PaymentLedger(@Qualifier("paymentJdbc") JdbcTemplate db) {
    this.db = db;
  }

  @EventListener
  public void observe(OrderEvents.Intent event) {
    int changed =
        db.update(
            """
            insert into payment.payment_intent as p(id,order_id,amount_pence,currency,status,settled_at)
            values(?,?,?,'GBP',?,?) on conflict(id) do update set
              status=excluded.status, settled_at=coalesce(p.settled_at,excluded.settled_at),
              revision=p.revision+1, updated_at=now()
            where p.order_id=excluded.order_id and p.amount_pence=excluded.amount_pence
              and (p.settled_at is null or excluded.status='succeeded')
            """,
            event.intentId(),
            event.orderId(),
            event.amount(),
            event.status(),
            event.settledAt() == null ? null : Timestamp.from(event.settledAt()));
    if (changed != 1) throw new IllegalStateException("Payment ledger conflict");
    db.update(
        "insert into payment.payment_attempt(intent_id,operation,status) values(?,?,?)",
        event.intentId(),
        event.operation(),
        event.status());
  }

  @EventListener
  public void refunded(OrderEvents.Refund event) {
    db.update(
        "insert into payment.refund(id,intent_id,amount_pence) values(?,?,?)",
        event.refundId(),
        event.intentId(),
        event.amount());
  }
}
