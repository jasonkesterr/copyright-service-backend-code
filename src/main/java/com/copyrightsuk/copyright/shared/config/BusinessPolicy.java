package com.copyrightsuk.copyright.shared.config;

import jakarta.validation.constraints.*;
import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties("copyright.policy")
@Validated
public record BusinessPolicy(
    @NotEmpty Map<String, @PositiveOrZero Long> prices,
    @Min(0) @Max(10000) Integer taxBasisPoints,
    @NotEmpty Map<String, @PositiveOrZero Long> delivery,
    @NotEmpty Map<String, String> postalPatterns,
    @NotBlank String declarationVersion,
    @Min(1) int maxPrimaryClaimants,
    @Min(1) int retentionYears,
    @Min(1) int maxDownloads,
    @NotNull Duration downloadValidity,
    @NotNull Duration quoteValidity,
    @NotNull Duration invitationValidity,
    @NotNull Duration claimValidity,
    @NotNull Duration uploadValidity,
    @Positive long maxFileBytes,
    @Positive long maxAccountStagingBytes,
    @Min(5242880) long partSizeBytes,
    @NotEmpty java.util.Set<String> allowedMimeTypes,
    @NotBlank String refundPolicy,
    @NotBlank String referencePrefix,
    @NotBlank String certificateSupersessionPolicy) {
  public BusinessPolicy {
    if (prices == null
        || !prices
            .keySet()
            .containsAll(
                java.util.Set.of(
                    "NEW_REGISTRATION_5",
                    "NEW_REGISTRATION_10",
                    "RENEWAL_5",
                    "RENEWAL_10",
                    "REGISTRATION_UPDATE",
                    "PAPER_CERTIFICATE",
                    "NOTICE_LABELS_SHEET",
                    "DUPLICATE_WORK_DIGITAL",
                    "DUPLICATE_WORK_CD",
                    "DUPLICATE_WORK_USB",
                    "STANDARD_TRANSFER",
                    "INHERITANCE_TRANSFER")))
      throw new IllegalArgumentException("All catalogue prices must be configured");
    if (postalPatterns != null) postalPatterns.values().forEach(java.util.regex.Pattern::compile);
    if (maxFileBytes > maxAccountStagingBytes
        || partSizeBytes > 5368709120L
        || maxFileBytes > partSizeBytes * 10000L)
      throw new IllegalArgumentException("Inconsistent upload limits");
    if (taxBasisPoints == null) throw new IllegalArgumentException("taxBasisPoints is required");
    if (refundPolicy != null
        && !java.util.Set.of("REJECT_PAID_CANCELLATION", "FULL_BEFORE_ACCEPTANCE")
            .contains(refundPolicy))
      throw new IllegalArgumentException("Unsupported refund policy");
    if (certificateSupersessionPolicy != null
        && !certificateSupersessionPolicy.equals("RETAIN_VERSION_VALIDITY"))
      throw new IllegalArgumentException("Unsupported certificate policy");
    for (var duration :
        java.util.Arrays.asList(
            downloadValidity, quoteValidity, invitationValidity, claimValidity, uploadValidity))
      if (duration != null && (duration.isNegative() || duration.isZero()))
        throw new IllegalArgumentException("Policy durations must be positive");
  }

  public long price(String sku) {
    Long price = prices.get(sku);
    if (price == null)
      throw com.copyrightsuk.copyright.shared.exception.ApiException.invalid(
          "Product price is not configured");
    return price;
  }
}
