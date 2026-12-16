package com.copyrightsuk.copyright.account.domain.repository;

import com.copyrightsuk.copyright.account.api.dto.request.AccountRequests.*;
import com.copyrightsuk.copyright.account.api.dto.response.AccountResponses.Registered;

public interface IdentityProvider {
  Registered register(Register request);

  IdentityResult login(Login request);

  IdentityResult verifyMfa(Mfa request);

  void requestReset(ResetRequest request);

  void confirmReset(ResetConfirm request);

  void verifyEmail(Verify request);

  Tokens refresh(String refreshToken);

  Tokens exchange(String code, String verifier, String redirectUri);

  void logout(String refreshToken);

  record Tokens(String accessToken, String refreshToken, String idToken, Integer expiresIn) {}

  record IdentityResult(String status, String challengeId, Integer expiresIn, Tokens tokens) {}
}
