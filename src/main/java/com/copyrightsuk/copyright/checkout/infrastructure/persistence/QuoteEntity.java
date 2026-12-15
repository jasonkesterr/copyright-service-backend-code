package com.copyrightsuk.copyright.checkout.infrastructure.persistence;

import com.copyrightsuk.copyright.checkout.CheckoutApi.PricedCart;
import com.copyrightsuk.copyright.shared.utility.VersionedEntity;
import jakarta.persistence.*;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@org.hibernate.annotations.Immutable
@Table(schema = "checkout", name = "checkout_quote")
public class QuoteEntity extends VersionedEntity {
  public String ownerId;
  public Instant expiresAt;

  @JdbcTypeCode(SqlTypes.JSON)
  public PricedCart snapshot;

  @ElementCollection
  @org.hibernate.annotations.OptimisticLock(excluded = true)
  @CollectionTable(
      schema = "checkout",
      name = "quote_line",
      joinColumns = @JoinColumn(name = "quote_id"))
  @OrderColumn(name = "position")
  public java.util.List<Line> lines = new java.util.ArrayList<>();

  @Embeddable
  public record Line(
      String itemType,
      String registrationId,
      String versionId,
      String transferId,
      int quantity,
      Integer termYears,
      Integer extensionYears,
      long unitPricePence,
      long taxPence) {}
}
