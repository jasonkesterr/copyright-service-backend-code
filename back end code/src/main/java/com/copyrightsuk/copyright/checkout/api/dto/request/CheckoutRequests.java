package com.copyrightsuk.copyright.checkout.api.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;

public final class CheckoutRequests {
  private CheckoutRequests() {}

  public enum ItemType {
    NEW_REGISTRATION,
    REGISTRATION_UPDATE,
    RENEWAL,
    PAPER_CERTIFICATE,
    NOTICE_LABELS_SHEET,
    DUPLICATE_WORK_DIGITAL,
    DUPLICATE_WORK_CD,
    DUPLICATE_WORK_USB,
    STANDARD_TRANSFER;

    public boolean physical() {
      return java.util.Set.of(
              PAPER_CERTIFICATE, NOTICE_LABELS_SHEET, DUPLICATE_WORK_CD, DUPLICATE_WORK_USB)
          .contains(this);
    }
  }

  public record CartItem(
      @NotNull ItemType itemType,
      @NotBlank @Size(max = 100) String registrationId,
      @Size(max = 100) String versionId,
      Integer termYears,
      Integer extensionYears,
      @Min(1) @Max(100) int quantity,
      @Size(max = 100) String transferId) {}

  public record Quote(
      @NotEmpty @Size(max = 100) List<@NotNull @Valid CartItem> items,
      @Pattern(regexp = "[A-Z]{2}") String shippingCountryCode) {}
}
