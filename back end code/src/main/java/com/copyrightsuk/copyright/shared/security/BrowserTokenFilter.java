package com.copyrightsuk.copyright.shared.security;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.filter.OncePerRequestFilter;

class BrowserTokenFilter extends OncePerRequestFilter {
  private final SecretCipher cipher;
  private final org.springframework.security.oauth2.jwt.JwtDecoder decoder;
  private final org.springframework.security.oauth2.server.resource.authentication
          .JwtAuthenticationConverter
      converter;

  BrowserTokenFilter(
      SecretCipher cipher,
      org.springframework.security.oauth2.jwt.JwtDecoder decoder,
      org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter
          converter) {
    this.cipher = cipher;
    this.decoder = decoder;
    this.converter = converter;
  }

  @Override
  protected void doFilterInternal(HttpServletRequest r, HttpServletResponse s, FilterChain chain)
      throws IOException, ServletException {
    if (r.getAttribute(CsrfToken.class.getName()) instanceof CsrfToken token) token.getToken();
    var session = r.getSession(false);
    if (!r.getRequestURI().startsWith("/api/v1/auth/")
        && session != null
        && session.getAttribute("identityAccess") instanceof String access) {
      try {
        var token = decoder.decode(cipher.decrypt(access));
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(converter.convert(token));
        SecurityContextHolder.setContext(context);
      } catch (org.springframework.security.oauth2.jwt.JwtException
          | com.copyrightsuk.copyright.shared.exception.ApiException invalid) {
        SecurityContextHolder.clearContext();
        SecurityConfiguration.write(
            s, 401, "INVALID_TOKEN", "Refresh your session or sign in again", r);
        return;
      }
    }
    var auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth instanceof JwtAuthenticationToken jwt
        && (jwt.getToken().getExpiresAt() == null
            || !jwt.getToken().getExpiresAt().isAfter(java.time.Instant.now()))
        && !java.util.Set.of("/api/v1/auth/session/refresh", "/api/v1/auth/logout")
            .contains(r.getRequestURI())) SecurityContextHolder.clearContext();
    chain.doFilter(r, s);
  }
}
