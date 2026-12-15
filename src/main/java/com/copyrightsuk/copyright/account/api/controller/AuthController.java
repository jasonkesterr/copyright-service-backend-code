package com.copyrightsuk.copyright.account.api.controller;

import com.copyrightsuk.copyright.account.AccountApi;
import com.copyrightsuk.copyright.shared.utility.CommandKey;
import com.copyrightsuk.copyright.account.api.dto.request.AccountRequests.*;
import com.copyrightsuk.copyright.account.api.dto.response.AccountResponses;
import com.copyrightsuk.copyright.account.application.service.SessionService;
import com.copyrightsuk.copyright.account.domain.repository.IdentityProvider;
import com.copyrightsuk.copyright.shared.config.BusinessPolicy;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
  private final AccountApi profiles;
  private final IdentityProvider identity;
  private final SessionService sessions;
  private final BusinessPolicy policy;

  public AuthController(
      AccountApi profiles, IdentityProvider identity, SessionService sessions, BusinessPolicy policy) {
    this.profiles = profiles;
    this.identity = identity;
    this.sessions = sessions;
    this.policy = policy;
  }

  @PostMapping("/register")
  public ResponseEntity<?> register(@Valid @RequestBody Register r) {
    if (r.address() != null) r.address().validate(policy.postalPatterns());
    var created = identity.register(r);
    if (r.address() != null) profiles.pendingAddress(created.accountId(), r.address());
    return ResponseEntity.status(201).body(created);
  }

  @PostMapping("/login")
  public Object login(
      @Valid @RequestBody Login r, HttpServletRequest request, HttpServletResponse response) {
    var result = identity.login(r);
    if (result.status().equals("AUTHENTICATED"))
      sessions.establish(result.tokens(), request, response);
    return new AccountResponses.Login(result.status(), result.challengeId(), result.expiresIn());
  }

  @PostMapping("/password-reset/request")
  public ResponseEntity<?> requestReset(@Valid @RequestBody ResetRequest r) {
    identity.requestReset(r);
    return ResponseEntity.accepted().body(new AccountResponses.Accepted(true));
  }

  @PostMapping("/password-reset/confirm")
  public ResponseEntity<Void> confirmReset(@Valid @RequestBody ResetConfirm r) {
    identity.confirmReset(r);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/verify-email")
  public ResponseEntity<Void> verify(@Valid @RequestBody Verify r) {
    identity.verifyEmail(r);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/mfa/verify")
  public Object mfa(
      @Valid @RequestBody Mfa r, HttpServletRequest request, HttpServletResponse response) {
    var result = identity.verifyMfa(r);
    if (!"AUTHENTICATED".equals(result.status()))
      throw new com.copyrightsuk.copyright.shared.exception.ApiException(
          401, "MFA_FAILED", "Authentication failed");
    sessions.establish(result.tokens(), request, response);
    return new AccountResponses.Authenticated("AUTHENTICATED");
  }

  @GetMapping("/oidc/start")
  public ResponseEntity<Void> start(
      @RequestParam(defaultValue = "/") String returnTo, HttpServletRequest request) {
    return ResponseEntity.status(302)
        .location(URI.create(sessions.start(returnTo, request)))
        .build();
  }

  @GetMapping("/oidc/callback")
  public ResponseEntity<Void> callback(
      @RequestParam String code,
      @RequestParam String state,
      HttpServletRequest request,
      HttpServletResponse response) {
    return ResponseEntity.status(302)
        .location(URI.create(sessions.callback(code, state, request, response)))
        .build();
  }

  @PostMapping("/logout")
  public ResponseEntity<Void> logout(HttpServletRequest request, HttpServletResponse response) {
    CommandKey.require(request.getHeader("Idempotency-Key"));
    sessions.logout(request, response);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/session/refresh")
  public Object refresh(HttpServletRequest request, HttpServletResponse response) {
    String key = CommandKey.require(request.getHeader("Idempotency-Key"));
    var session = request.getSession(false);
    if (session != null && key.equals(session.getAttribute("lastRefreshKey"))
        && session.getAttribute("lastRefreshExpiry") instanceof java.time.Instant expiry) {
      return new AccountResponses.Refreshed(expiry);
    }
    var expiresAt = sessions.refresh(request, response);
    var refreshed = request.getSession(false);
    refreshed.setAttribute("lastRefreshKey", key);
    refreshed.setAttribute("lastRefreshExpiry", expiresAt);
    return new AccountResponses.Refreshed(expiresAt);
  }
}
