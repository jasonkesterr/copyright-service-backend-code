package com.copyrightsuk.copyright.account.application.service;

import com.copyrightsuk.copyright.account.AccountApi;
import com.copyrightsuk.copyright.account.domain.repository.IdentityProvider;
import com.copyrightsuk.copyright.shared.exception.ApiException;
import com.copyrightsuk.copyright.shared.security.*;
import com.copyrightsuk.copyright.shared.utility.Hashes;
import jakarta.servlet.http.*;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

@Service
public class SessionService {
  private final IdentityProvider identity;
  private final JwtDecoder decoder;
  private final JwtAuthenticationConverter converter;
  private final SecretCipher cipher;
  private final AccountApi accounts;
  private final String issuer, client, callback;
  private final Set<String> returnPaths;
  private final Clock clock;
  private final JwtDecoder idTokens;

  public SessionService(
      IdentityProvider identity,
      JwtDecoder decoder,
      JwtAuthenticationConverter converter,
      SecretCipher cipher,
      AccountApi accounts,
      Clock clock,
      @Value("${copyright.identity.issuer}") String issuer,
      @Value("${copyright.identity.jwk-uri}") String jwks,
      @Value("${copyright.identity.client-id}") String client,
      @Value("${copyright.identity.callback-uri}") String callback,
      @Value("${copyright.identity.return-paths}") Set<String> paths) {
    this.identity = identity;
    this.decoder = decoder;
    this.converter = converter;
    this.cipher = cipher;
    this.accounts = accounts;
    this.issuer = issuer;
    this.client = client;
    this.callback = callback;
    this.returnPaths = paths;
    this.clock = clock;
    var idDecoder = NimbusJwtDecoder.withJwkSetUri(jwks).build();
    idDecoder.setJwtValidator(
        new org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator<>(
            JwtValidators.createDefaultWithIssuer(issuer),
            jwt ->
                jwt.getAudience().contains(client)
                    ? org.springframework.security.oauth2.core.OAuth2TokenValidatorResult.success()
                    : org.springframework.security.oauth2.core.OAuth2TokenValidatorResult.failure(
                        new org.springframework.security.oauth2.core.OAuth2Error(
                            "invalid_token"))));
    this.idTokens = idDecoder;
  }

  public Instant establish(
      IdentityProvider.Tokens tokens, HttpServletRequest request, HttpServletResponse response) {
    if (tokens == null || tokens.accessToken() == null || tokens.refreshToken() == null)
      throw ApiException.unavailable();
    var jwt = decoder.decode(tokens.accessToken());
    if (converter.convert(jwt).getAuthorities().stream()
        .noneMatch(a -> a.getAuthority().equals("ROLE_USER"))) throw ApiException.forbidden();
    if (!Boolean.TRUE.equals(jwt.getClaimAsBoolean("email_verified")))
      throw new ApiException(403, "EMAIL_UNVERIFIED", "Verify your email before signing in");
    if (request.getSession(false) != null) request.changeSessionId();
    var session = request.getSession(true);
    var context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(converter.convert(jwt));
    SecurityContextHolder.setContext(context);
    accounts.profile(Actor.current());
    session.removeAttribute("lastRefreshKey");
    session.removeAttribute("lastRefreshExpiry");
    session.setAttribute("identityAccess", cipher.encrypt(tokens.accessToken()));
    session.setAttribute("identityRefresh", cipher.encrypt(tokens.refreshToken()));
    return jwt.getExpiresAt();
  }

  public Instant refresh(HttpServletRequest request, HttpServletResponse response) {
    var s = request.getSession(false);
    if (s == null || s.getAttribute("identityRefresh") == null)
      throw new ApiException(401, "SESSION_REQUIRED", "Sign in again");
    return establish(
        identity.refresh(cipher.decrypt((String) s.getAttribute("identityRefresh"))),
        request,
        response);
  }

  public void logout(HttpServletRequest request, HttpServletResponse response) {
    var s = request.getSession(false);
    if (s == null) throw new ApiException(401, "SESSION_REQUIRED", "No browser session exists");
    String encrypted = (String) s.getAttribute("identityRefresh");
    try {
      if (encrypted != null) identity.logout(cipher.decrypt(encrypted));
    } finally {
      s.invalidate();
      SecurityContextHolder.clearContext();
      response.addHeader(
          "Set-Cookie", "SESSION=; Path=/; Max-Age=0; HttpOnly; Secure; SameSite=Lax");
    }
  }

  public String start(String returnTo, HttpServletRequest request) {
    if (!returnPaths.contains(returnTo))
      throw new ApiException(400, "INVALID_REDIRECT", "Return path is not allowed");
    String state = Hashes.token(), nonce = Hashes.token(), verifier = Hashes.token();
    var s = request.getSession(true);
    s.setAttribute("oidcState", state);
    s.setAttribute("oidcNonce", nonce);
    s.setAttribute("oidcVerifier", verifier);
    s.setAttribute("oidcReturn", returnTo);
    s.setAttribute("oidcExpires", clock.instant().plusSeconds(300));
    String challenge =
        Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(java.util.HexFormat.of().parseHex(Hashes.sha256(verifier)));
    return UriComponentsBuilder.fromUriString(issuer + "/protocol/openid-connect/auth")
        .queryParam("client_id", client)
        .queryParam("redirect_uri", callback)
        .queryParam("response_type", "code")
        .queryParam("scope", "openid profile email")
        .queryParam("state", state)
        .queryParam("nonce", nonce)
        .queryParam("code_challenge", challenge)
        .queryParam("code_challenge_method", "S256")
        .build()
        .encode()
        .toUriString();
  }

  public String callback(
      String code, String state, HttpServletRequest request, HttpServletResponse response) {
    var s = request.getSession(false);
    if (s == null
        || s.getAttribute("oidcState") == null
        || !java.security.MessageDigest.isEqual(
            state.getBytes(java.nio.charset.StandardCharsets.UTF_8),
            ((String) s.getAttribute("oidcState"))
                .getBytes(java.nio.charset.StandardCharsets.UTF_8))
        || ((Instant) s.getAttribute("oidcExpires")).isBefore(clock.instant()))
      throw new ApiException(400, "INVALID_OIDC_STATE", "Invalid or expired sign-in state");
    String nonce = (String) s.getAttribute("oidcNonce"),
        verifier = (String) s.getAttribute("oidcVerifier"),
        target = (String) s.getAttribute("oidcReturn");
    for (String name :
        List.of("oidcState", "oidcNonce", "oidcVerifier", "oidcReturn", "oidcExpires"))
      s.removeAttribute(name);
    var tokens = identity.exchange(code, verifier, callback);
    var idToken = idTokens.decode(tokens.idToken());
    if (!nonce.equals(idToken.getClaimAsString("nonce"))
        || !idToken.getSubject().equals(decoder.decode(tokens.accessToken()).getSubject()))
      throw new ApiException(401, "INVALID_OIDC_NONCE", "Sign-in validation failed");
    establish(tokens, request, response);
    return target;
  }
}
