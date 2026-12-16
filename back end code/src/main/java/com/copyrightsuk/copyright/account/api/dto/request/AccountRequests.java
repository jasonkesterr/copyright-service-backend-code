package com.copyrightsuk.copyright.account.api.dto.request;

import com.copyrightsuk.copyright.shared.validation.Address;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public final class AccountRequests {
  private AccountRequests() {}

  public record Register(
      @NotBlank @Email @Size(max = 254) String email,
      @NotBlank @Size(min = 1, max = 1024) String password,
      @NotBlank @Size(max = 200) String name,
      @Valid Address address) {}

  public record Login(
      @NotBlank @Email @Size(max = 254) String email,
      @NotBlank @Size(max = 1024) String password) {}

  public record ResetRequest(@NotBlank @Email @Size(max = 254) String email) {}

  public record ResetConfirm(
      @NotBlank @Size(max = 2048) String token, @NotBlank @Size(max = 1024) String newPassword) {}

  public record Mfa(
      @NotBlank @Size(max = 2048) String challengeId,
      @NotBlank @Pattern(regexp = "[0-9]{6,8}") String otp) {}

  public record Verify(@NotBlank @Size(max = 2048) String token) {}

  public record Edit(
      @Size(min = 1, max = 200) String name,
      @Size(max = 200) String organization,
      @Size(max = 50) String phone,
      @Valid Address shippingAddress,
      @Valid Address billingAddress) {}
}
