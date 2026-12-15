package com.copyrightsuk.copyright.orders.infrastructure.persistence;

import com.copyrightsuk.copyright.checkout.api.dto.request.CheckoutRequests.ItemType;
import com.copyrightsuk.copyright.registration.RegistrationApi.FileReference;
import com.copyrightsuk.copyright.shared.utility.VersionedEntity;
import jakarta.persistence.*;
import java.util.*;

@Entity
@Table(schema = "orders", name = "order_item")
public class OrderItemEntity extends VersionedEntity {
  public String orderId;

  @Enumerated(EnumType.STRING)
  public ItemType itemType;

  public String registrationId;
  public String versionId;
  public Integer termYears;
  public Integer extensionYears;
  public int quantity;
  public String transferId;
  public long unitPricePence;
  public long taxPence;
  public String status = "PENDING_PAYMENT";
  public String trackingNumber;

  @ElementCollection
  @CollectionTable(
      schema = "orders",
      name = "order_item_file",
      joinColumns = @JoinColumn(name = "item_id"))
  @OrderColumn(name = "position")
  @org.hibernate.annotations.OptimisticLock(excluded = true)
  public List<FileReference> files = new ArrayList<>();
}
