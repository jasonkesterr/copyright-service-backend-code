package com.copyrightsuk.copyright.orders.api.dto.request;

import com.copyrightsuk.copyright.checkout.api.dto.request.CheckoutRequests.CartItem;
import com.copyrightsuk.copyright.shared.validation.Address;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;

public final class OrderRequests {
  private OrderRequests() {}

  public record Create(
      @NotEmpty @Size(max = 100) List<@NotNull @Valid CartItem> items,
      @AssertTrue boolean declarationAccepted,
      @Valid Address shippingAddress,
      @Size(max = 100) String quoteId,
      @Size(max = 100) String declarationVersion) {}

  public record Cancel(@Size(max = 5000) String reason) {}

  public record Dispatch(
      @NotBlank @Size(max = 100) String courier,
      @NotBlank @Size(max = 200) String trackingNumber,
      java.time.Instant dispatchedAt,
      @Size(max = 200) String verificationRef) {}

  public record Reason(@NotBlank @Size(max = 5000) String reason) {}
}
