package com.copyrightsuk.copyright.orders.api.dto.response;

import com.copyrightsuk.copyright.checkout.api.dto.request.CheckoutRequests.ItemType;
import com.copyrightsuk.copyright.shared.validation.Address;
import java.time.Instant;
import java.util.List;

public final class OrderResponses {
  private OrderResponses() {}

  public record Created(
      String orderId,
      String orderNumber,
      String status,
      long totalPence,
      String currency,
      String paymentIntentClientSecret) {}

  public record Retried(String orderId, String status, String paymentIntentClientSecret) {}

  public record Result(String orderId, String status) {}

  public record Dispatched(String orderId, String status, String trackingNumber) {}

  public record Item(
      ItemType itemType,
      String registrationId,
      String versionId,
      Integer termYears,
      Integer extensionYears,
      int quantity,
      String transferId,
      String orderItemId,
      long unitPricePence,
      String status,
      String trackingNumber) {}

  public record Grant(
      String grantId,
      String registrationId,
      String versionId,
      String status,
      Instant expiresAt,
      int maxDownloads,
      int downloadCount) {}

  public record Summary(
      String orderId,
      String orderNumber,
      String status,
      long totalPence,
      String currency,
      Instant createdAt,
      String receiptUrl,
      String trackingNumber,
      @com.fasterxml.jackson.annotation.JsonIgnore String etag) {}

  public record Detail(
      String orderId,
      String orderNumber,
      String status,
      long totalPence,
      String currency,
      Instant createdAt,
      String receiptUrl,
      String trackingNumber,
      List<Item> items,
      String paymentStatus,
      Address shippingAddress,
      List<Grant> grants) {
    public Detail withGrants(List<Grant> grants) {
      return new Detail(
          orderId,
          orderNumber,
          status,
          totalPence,
          currency,
          createdAt,
          receiptUrl,
          trackingNumber,
          items,
          paymentStatus,
          shippingAddress,
          grants);
    }
  }
}
