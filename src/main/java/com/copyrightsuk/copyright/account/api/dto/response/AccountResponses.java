package com.copyrightsuk.copyright.account.api.dto.response;

import com.copyrightsuk.copyright.shared.validation.Address;
import java.time.Instant;

public final class AccountResponses {
  private AccountResponses() {}

  public record Registered(String accountId, String status) {}

  public record Login(String status, String challengeId, Integer expiresIn) {}

  public record Accepted(boolean accepted) {}

  public record Authenticated(String status) {}

  public record Refreshed(Instant expiresAt) {}

  public record Profile(
      String accountId,
      String email,
      boolean emailVerified,
      String name,
      String organization,
      String phone,
      Address shippingAddress,
      Address billingAddress) {}
}
