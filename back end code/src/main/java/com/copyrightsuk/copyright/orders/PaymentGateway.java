package com.copyrightsuk.copyright.orders;

public interface PaymentGateway {
  Intent create(String orderId, String ownerId, long amount);

  Intent retrieve(String intentId);

  Intent cancel(String intentId, String idempotencyKey);

  String refund(String intentId, long amount, String idempotencyKey);

  record Intent(
      String id,
      String status,
      long amount,
      String currency,
      String orderId,
      String ownerId,
      String clientSecret,
      boolean live) {}
}
