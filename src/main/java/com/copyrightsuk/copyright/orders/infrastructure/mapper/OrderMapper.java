package com.copyrightsuk.copyright.orders.infrastructure.mapper;

import com.copyrightsuk.copyright.orders.api.dto.response.OrderResponses.*;
import com.copyrightsuk.copyright.orders.infrastructure.persistence.*;
import java.util.List;

public final class OrderMapper {
  private OrderMapper() {}

  public static String receipt(OrderEntity o) {
    return o.settledAt == null ? null : "/api/v1/orders/" + o.id() + "/receipt";
  }

  public static Summary summary(OrderEntity o) {
    return new Summary(
        o.id(),
        o.orderNumber,
        o.status,
        o.totalPence,
        o.currency,
        o.createdAt(),
        receipt(o),
        o.trackingNumber,
        o.etag());
  }

  public static Item item(OrderItemEntity i) {
    return new Item(
        i.itemType,
        i.registrationId,
        i.versionId,
        i.termYears,
        i.extensionYears,
        i.quantity,
        i.transferId,
        i.id(),
        i.unitPricePence,
        i.status,
        i.trackingNumber);
  }

  public static Detail detail(OrderEntity o, List<OrderItemEntity> items) {
    return new Detail(
        o.id(),
        o.orderNumber,
        o.status,
        o.totalPence,
        o.currency,
        o.createdAt(),
        receipt(o),
        o.trackingNumber,
        items.stream().map(OrderMapper::item).toList(),
        o.paymentStatus,
        o.shippingAddress,
        List.of());
  }
}
