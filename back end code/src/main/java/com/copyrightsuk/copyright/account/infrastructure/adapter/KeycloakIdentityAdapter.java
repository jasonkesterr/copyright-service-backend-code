package com.copyrightsuk.copyright.account.infrastructure.adapter;

import com.copyrightsuk.copyright.account.api.dto.request.AccountRequests.*;
import com.copyrightsuk.copyright.account.api.dto.response.AccountResponses.Registered;
import com.copyrightsuk.copyright.account.domain.repository.IdentityProvider;
import com.copyrightsuk.copyright.shared.exception.ApiException;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;

@Component
public class KeycloakIdentityAdapter implements IdentityProvider {
  private final RestClient client;
  private final String issuer, clientId, secret;

  public KeycloakIdentityAdapter(
      @Value("${copyright.identity.issuer}") String issuer,
      @Value("${copyright.identity.client-id}") String clientId,
      @Value("${copyright.identity.client-secret}") String secret) {
    this.issuer = issuer;
    this.clientId = clientId;
    this.secret = secret;
    var http =
        java.net.http.HttpClient.newBuilder()
            .connectTimeout(java.time.Duration.ofSeconds(5))
            .build();
    var factory = new org.springframework.http.client.JdkClientHttpRequestFactory(http);
    factory.setReadTimeout(java.time.Duration.ofSeconds(15));
    this.client = RestClient.builder().requestFactory(factory).build();
  }

  private <T> T invoke(String path, Object body, Class<T> type) {
    try {
      return client
          .post()
          .uri(issuer + "/copyright-compat/" + path)
          .headers(h -> h.setBasicAuth(clientId, secret))
          .contentType(MediaType.APPLICATION_JSON)
          .body(body)
          .retrieve()
          .body(type);
    } catch (org.springframework.web.client.RestClientResponseException e) {
      throw new ApiException(
          switch (e.getStatusCode().value()) {
            case 400, 401, 409, 410, 422, 429 -> e.getStatusCode().value();
            default -> 503;
          },
          "IDENTITY_REQUEST_FAILED",
          "Identity request could not be completed");
    } catch (org.springframework.web.client.RestClientException e) {
      throw ApiException.unavailable();
    }
  }

  @Override
  public Registered register(Register request) {
    return invoke("register", request, Registered.class);
  }

  @Override
  public IdentityResult login(Login request) {
    return invoke("login", request, IdentityResult.class);
  }

  @Override
  public IdentityResult verifyMfa(Mfa request) {
    return invoke("mfa/verify", request, IdentityResult.class);
  }

  @Override
  public void requestReset(ResetRequest request) {
    invoke("password-reset/request", request, Void.class);
  }

  @Override
  public void confirmReset(ResetConfirm request) {
    invoke("password-reset/confirm", request, Void.class);
  }

  @Override
  public void verifyEmail(Verify request) {
    invoke("verify-email", request, Void.class);
  }

  private Tokens token(LinkedMultiValueMap<String, String> form) {
    try {
      var map =
          client
              .post()
              .uri(issuer + "/protocol/openid-connect/token")
              .headers(h -> h.setBasicAuth(clientId, secret))
              .contentType(MediaType.APPLICATION_FORM_URLENCODED)
              .body(form)
              .retrieve()
              .body(Map.class);
      if (map == null || !(map.get("access_token") instanceof String))
        throw ApiException.unavailable();
      return new Tokens(
          (String) map.get("access_token"),
          (String) map.get("refresh_token"),
          (String) map.get("id_token"),
          ((Number) map.get("expires_in")).intValue());
    } catch (org.springframework.web.client.RestClientResponseException e) {
      if (e.getStatusCode().value() == 400 || e.getStatusCode().value() == 401)
        throw new ApiException(401, "SESSION_EXPIRED", "Sign in again");
      throw ApiException.unavailable();
    } catch (org.springframework.web.client.RestClientException e) {
      throw ApiException.unavailable();
    }
  }

  @Override
  public Tokens refresh(String refresh) {
    var form = new LinkedMultiValueMap<String, String>();
    form.add("grant_type", "refresh_token");
    form.add("refresh_token", refresh);
    return token(form);
  }

  @Override
  public Tokens exchange(String code, String verifier, String redirect) {
    var form = new LinkedMultiValueMap<String, String>();
    form.add("grant_type", "authorization_code");
    form.add("code", code);
    form.add("code_verifier", verifier);
    form.add("redirect_uri", redirect);
    return token(form);
  }

  @Override
  public void logout(String refresh) {
    var form = new LinkedMultiValueMap<String, String>();
    form.add("refresh_token", refresh);
    try {
      client
          .post()
          .uri(issuer + "/protocol/openid-connect/logout")
          .headers(h -> h.setBasicAuth(clientId, secret))
          .contentType(MediaType.APPLICATION_FORM_URLENCODED)
          .body(form)
          .retrieve()
          .toBodilessEntity();
    } catch (org.springframework.web.client.RestClientException e) {
      throw ApiException.unavailable();
    }
  }
}
