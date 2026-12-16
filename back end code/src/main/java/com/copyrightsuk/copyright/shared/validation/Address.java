package com.copyrightsuk.copyright.shared.validation;

import jakarta.validation.constraints.*;

@jakarta.persistence.Embeddable
public record Address(
    @NotBlank @Size(max = 200) String line1,
    @Size(max = 200) String line2,
    @NotBlank @Size(max = 100) String city,
    @Size(max = 100) String region,
    @NotBlank @Size(max = 20) String postalCode,
    @NotBlank @Pattern(regexp = "[A-Z]{2}") String countryCode) {
  public void validate(java.util.Map<String, String> patterns) {
    String pattern = patterns.get(countryCode);
    if (pattern == null || !postalCode.matches(pattern))
      throw com.copyrightsuk.copyright.shared.exception.ApiException.invalid(
          "Unsupported country or invalid postal code");
  }
}
