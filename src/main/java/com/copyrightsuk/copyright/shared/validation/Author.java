package com.copyrightsuk.copyright.shared.validation;

import jakarta.validation.constraints.*;

@jakarta.persistence.Embeddable
public record Author(
    @NotBlank @Size(max = 200) String fullName,
    @NotBlank @Size(max = 100) String role,
    @NotBlank @Pattern(regexp = "[A-Z]{2}") String country,
    boolean isPrimaryClaimant) {}
