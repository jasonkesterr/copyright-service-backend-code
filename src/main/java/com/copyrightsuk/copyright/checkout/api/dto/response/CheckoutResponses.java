package com.copyrightsuk.copyright.checkout.api.dto.response;

import java.time.Instant;

public final class CheckoutResponses {
  private CheckoutResponses() {}

  public record Quote(
      long subtotalPence,
      long shippingPence,
      long taxPence,
      long totalPence,
      String currency,
      boolean requiresShippingAddress,
      String quoteId,
      Instant expiresAt) {}
}
