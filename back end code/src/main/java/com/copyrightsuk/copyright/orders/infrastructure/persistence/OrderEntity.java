package com.copyrightsuk.copyright.orders.infrastructure.persistence;

import com.copyrightsuk.copyright.shared.utility.VersionedEntity;
import com.copyrightsuk.copyright.shared.validation.Address;
import jakarta.persistence.*;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(schema = "orders", name = "customer_order")
public class OrderEntity extends VersionedEntity {
  public String ownerId;
  public String orderNumber;
  public String status = "PENDING_PAYMENT";
  public long subtotalPence;
  public long shippingPence;
  public long taxPence;
  public long totalPence;
  public String currency = "GBP";

  @JdbcTypeCode(SqlTypes.JSON)
  public Address shippingAddress;

  public String paymentIntentId;
  public String paymentStatus = "UNPAID";
  public Instant settledAt;
  public String declarationVersion;
  public Instant declarationAcceptedAt;
  public String courier;
  public String trackingNumber;
  public Instant dispatchedAt;
  public String verificationRef;
}
