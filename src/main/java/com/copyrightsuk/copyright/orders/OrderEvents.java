package com.copyrightsuk.copyright.orders;

import java.time.Instant;
import java.util.List;

/** Verified observations only. Never include the processor client secret or a shipping address. */
public final class OrderEvents {
  private OrderEvents() {}

  public record Intent(
      String intentId,
      String orderId,
      long amount,
      String status,
      String operation,
      Instant settledAt) {}

  public record Refund(String refundId, String intentId, long amount) {}

  public record Dispatch(
      String orderId,
      String courier,
      String tracking,
      Instant at,
      String verification,
      String operator,
      List<String> itemIds) {}
}
