package com.copyrightsuk.copyright.shared.security;

import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;

@Configuration
@EnableMethodSecurity
public class SecurityConfiguration {
  @Bean
  JwtDecoder jwtDecoder(
      @Value("${copyright.identity.issuer}") String issuer,
      @Value("${copyright.identity.jwk-uri}") String jwks,
      @Value("${copyright.identity.audience}") String audience) {
    var decoder = NimbusJwtDecoder.withJwkSetUri(jwks).build();
    OAuth2TokenValidator<Jwt> audienceValidator =
        jwt ->
            jwt.getExpiresAt() != null
                    && jwt.getSubject() != null
                    && jwt.getAudience() != null
                    && jwt.getAudience().contains(audience)
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(
                    new OAuth2Error("invalid_token", "Invalid audience", null));
    decoder.setJwtValidator(
        new DelegatingOAuth2TokenValidator<>(
            JwtValidators.createDefaultWithIssuer(issuer), audienceValidator));
    return decoder;
  }

  @Bean
  JwtAuthenticationConverter jwtAuthenticationConverter() {
    var converter = new JwtAuthenticationConverter();
    converter.setJwtGrantedAuthoritiesConverter(
        jwt -> {
          var result = new ArrayList<org.springframework.security.core.GrantedAuthority>();
          var access = jwt.getClaimAsMap("realm_access");
          if (access != null && access.get("roles") instanceof List<?> roles)
            for (Object role : roles)
              if (role instanceof String value)
                result.add(new SimpleGrantedAuthority("ROLE_" + value));
          return result;
        });
    return converter;
  }

  private void common(HttpSecurity http, JwtAuthenticationConverter converter) throws Exception {
    http.authorizeHttpRequests(
        a ->
            a.requestMatchers(
                    "/api/v1/auth/register",
                    "/api/v1/auth/login",
                    "/api/v1/auth/mfa/verify",
                    "/api/v1/auth/password-reset/**",
                    "/api/v1/auth/verify-email",
                    "/api/v1/auth/oidc/**",
                    "/api/v1/public/verify/**",
                    "/api/v1/webhooks/payment")
                .permitAll()
                .requestMatchers("/actuator/**")
                .hasRole("MONITORING")
                .requestMatchers("/api/v1/admin/orders/*/fulfill", "/api/v1/admin/orders")
                .hasRole("FULFILLMENT_OPS")
                .requestMatchers("/api/v1/admin/transfers/**", "/api/v1/admin/transfers")
                .hasRole("COMPLIANCE_ADMIN")
                .requestMatchers("/api/v1/admin/audit-events")
                .hasRole("AUDIT_ADMIN")
                .requestMatchers("/api/v1/admin/orders/*/reconcile")
                .hasRole("PAYMENT_ADMIN")
                .requestMatchers("/api/v1/admin/jobs/**")
                .hasRole("OPERATIONS_ADMIN")
                .requestMatchers("/api/v1/auth/logout", "/api/v1/auth/session/refresh")
                .access(
                    (authentication, c) -> {
                      var session = c.getRequest().getSession(false);
                      return new org.springframework.security.authorization.AuthorizationDecision(
                          session != null && session.getAttribute("identityRefresh") != null);
                    })
                .requestMatchers("/api/v1/**")
                .hasRole("USER")
                .anyRequest()
                .denyAll());

    http.exceptionHandling(
        e ->
            e.authenticationEntryPoint(
                    (r, s, x) -> write(s, 401, "UNAUTHENTICATED", "Authentication required", r))
                .accessDeniedHandler((r, s, x) -> write(s, 403, "FORBIDDEN", "Access denied", r)));
    http.headers(
        h ->
            h.contentSecurityPolicy(
                c -> c.policyDirectives("default-src 'none'; frame-ancestors 'none'")));
  }

  static void write(
      jakarta.servlet.http.HttpServletResponse s,
      int status,
      String code,
      String message,
      jakarta.servlet.http.HttpServletRequest r)
      throws java.io.IOException {
    s.setStatus(status);
    s.setContentType("application/json");
    s.getWriter()
        .write(
            "{\"error\":{\"code\":\""
                + code
                + "\",\"message\":\""
                + message
                + "\",\"details\":[],\"requestId\":\""
                + r.getAttribute("requestId")
                + "\"}}");
  }

  @Bean
  @Order(0)
  @org.springframework.context.annotation.Profile({"local", "dev"})
  SecurityFilterChain docs(HttpSecurity http) throws Exception {
    return http.securityMatcher(
            "/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**", "/openapi.json")
        .authorizeHttpRequests(a -> a.anyRequest().permitAll())
        .build();
  }

  @Bean
  @Order(1)
  SecurityFilterChain bearer(HttpSecurity http, JwtAuthenticationConverter converter)
      throws Exception {
    http.securityMatcher(
        r ->
            r.getHeader("Authorization") != null
                && r.getHeader("Authorization").startsWith("Bearer ")
                && !r.getRequestURI().startsWith("/api/v1/auth/"));
    common(http, converter);
    http.oauth2ResourceServer(
        o ->
            o.jwt(j -> j.jwtAuthenticationConverter(converter))
                .authenticationEntryPoint(
                    (r, s, e) -> write(s, 401, "UNAUTHENTICATED", "Authentication required", r)));
    http.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .csrf(c -> c.disable());
    return http.build();
  }

  @Bean
  @Order(2)
  SecurityFilterChain browser(
      HttpSecurity http,
      JwtAuthenticationConverter converter,
      SecretCipher cipher,
      JwtDecoder decoder)
      throws Exception {
    http.requestCache(c -> c.disable());
    common(http, converter);
    http.securityContext(
        s -> s.securityContextRepository(new HttpSessionSecurityContextRepository()));
    // SessionService rotates the session ID at sign-in and refresh. Restoring a session
    // on each request must not trigger another authentication or clear its CSRF cookie.
    http.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED));
    http.csrf(
        c ->
            c.csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                .csrfTokenRequestHandler(
                    new org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler())
                .ignoringRequestMatchers(
                    "/api/v1/webhooks/payment",
                    "/api/v1/auth/register",
                    "/api/v1/auth/login",
                    "/api/v1/auth/mfa/verify",
                    "/api/v1/auth/verify-email",
                    "/api/v1/auth/password-reset/**"));
    http.addFilterBefore(
        new BrowserTokenFilter(cipher, decoder, converter),
        org.springframework.security.web.access.intercept.AuthorizationFilter.class);
    return http.build();
  }
}
