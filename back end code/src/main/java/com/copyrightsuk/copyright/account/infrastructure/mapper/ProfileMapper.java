package com.copyrightsuk.copyright.account.infrastructure.mapper;

import com.copyrightsuk.copyright.account.api.dto.response.AccountResponses.Profile;
import com.copyrightsuk.copyright.account.infrastructure.persistence.ProfileEntity;

public final class ProfileMapper {
  private ProfileMapper() {}

  public static Profile map(ProfileEntity e) {
    return new Profile(
        e.id(),
        e.email,
        e.emailVerified,
        e.name,
        e.organization,
        e.phone,
        e.addresses.get("SHIPPING"),
        e.addresses.get("BILLING"));
  }
}
