package com.copyrightsuk.copyright.transfer.api.dto.request;

import com.copyrightsuk.copyright.shared.validation.Address;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public final class TransferRequests {
  private TransferRequests() {}

  public enum TransferType {
    STANDARD,
    INHERITANCE
  }

  public enum Decision {
    APPROVED,
    REJECTED
  }

  public record Create(
      @NotNull TransferType transferType,
      @NotBlank @Size(max = 200) String toName,
      @NotBlank @Email @Size(max = 254) String toEmail,
      @NotBlank @Size(max = 5000) String reason,
      @Size(max = 100) String supportingDocumentUploadId,
      @Size(max = 200) String toOrganization,
      @Valid Address toAddress) {}

  public record Accept(@Size(max = 2048) String acceptanceToken, Boolean declarationAccepted) {}

  public record Cancel(@Size(max = 5000) String reason) {}

  public record Draft(@NotBlank @Size(max = 100) String registrationId) {}

  public record Verify(
      @NotNull Decision decision, @NotBlank @Size(max = 10000) String complianceNotes) {}
}
