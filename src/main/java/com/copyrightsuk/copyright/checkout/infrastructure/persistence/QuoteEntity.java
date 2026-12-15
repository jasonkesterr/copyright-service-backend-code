package com.copyrightsuk.copyright.checkout.infrastructure.persistence;

import com.copyrightsuk.copyright.checkout.CheckoutApi.PricedCart;
import com.copyrightsuk.copyright.shared.utility.VersionedEntity;
import jakarta.persistence.*;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "checkout_quote")
public class QuoteEntity extends VersionedEntity {
  public String ownerId;
  public Instant expiresAt;

  @JdbcTypeCode(SqlTypes.JSON)
  public PricedCart snapshot;
}
