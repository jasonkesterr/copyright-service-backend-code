package com.copyrightsuk.copyright.account;

import com.copyrightsuk.copyright.account.api.dto.request.AccountRequests.Edit;
import com.copyrightsuk.copyright.account.api.dto.response.AccountResponses.Profile;
import com.copyrightsuk.copyright.shared.security.Actor;

public interface AccountApi {
  void pendingAddress(String subject,com.copyrightsuk.copyright.shared.validation.Address address);
  Profile profile(Actor actor);

  Profile update(Actor actor, String etag, Edit request);

  String etag(Actor actor);

  Profile internalProfile(String accountId);
}
