package com.copyrightsuk.copyright.shared.security;

import com.copyrightsuk.copyright.shared.exception.ApiException;
import java.time.*;
import java.util.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

public record Actor(
    String id,
    String email,
    boolean emailVerified,
    String name,
    Set<String> roles,
    String sessionId,
    Instant authenticatedAt,
    List<String> methods) {
  public static Actor current() {
    var auth = SecurityContextHolder.getContext().getAuthentication();
    if (!(auth instanceof JwtAuthenticationToken token) || !auth.isAuthenticated())
      throw new ApiException(401, "UNAUTHENTICATED", "Authentication required");
    var jwt = token.getToken();
    return new Actor(
        jwt.getSubject(),
        jwt.getClaimAsString("email"),
        Boolean.TRUE.equals(jwt.getClaimAsBoolean("email_verified")),
        jwt.getClaimAsString("name"),
        auth.getAuthorities().stream()
            .map(a -> a.getAuthority().replaceFirst("^ROLE_", ""))
            .collect(java.util.stream.Collectors.toSet()),
        jwt.getClaimAsString("sid"),
        jwt.getClaimAsInstant("auth_time"),
        Optional.ofNullable(jwt.getClaimAsStringList("amr")).orElse(List.of()));
  }

  public void verified() {
    if (!emailVerified || email == null || email.isBlank())
      throw new ApiException(403, "EMAIL_UNVERIFIED", "A verified email address is required");
  }

  public void role(String role) {
    if (!roles.contains(role)) throw ApiException.forbidden();
  }

  public void stepUp(Clock clock, Duration age) {
    if (authenticatedAt == null
        || authenticatedAt.isAfter(clock.instant().plusSeconds(30))
        || authenticatedAt.plus(age).isBefore(clock.instant())
        || methods.stream().noneMatch(java.util.Set.of("otp", "mfa", "hwk", "swk")::contains))
      throw new ApiException(
          403, "STEP_UP_REQUIRED", "Recent multi-factor authentication is required");
  }

  public String binding() {
    if (sessionId == null || sessionId.isBlank())
      throw new ApiException(403, "SESSION_REQUIRED", "A session-bound identity is required");
    return com.copyrightsuk.copyright.shared.utility.Hashes.sha256(id + ":" + sessionId);
  }
}
