package com.copyrightsuk.copyright.shared.config;

import java.net.URI;
import java.util.List;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

/** Validate before constructing clients or connecting to production data stores. */
@Configuration(proxyBeanMethods = false)
@Profile("prod")
public class ProductionChecks {
  @Bean
  static BeanFactoryPostProcessor validateProduction(Environment env) {
    return factory -> validate(env);
  }

  static void validate(Environment env) {
    if (env.matchesProfiles("local", "dev", "test")) {
      throw new IllegalStateException("Production cannot be combined with development profiles");
    }
    for (var key : List.of(
        "spring.datasource.password", "copyright.storage.kms-key", "copyright.signing.kms-key",
        "copyright.signing.trust-pem", "copyright.signing.crl-pem", "copyright.tsa.crl-pem",
        "copyright.signing.certificate-pem", "copyright.identity.client-secret",
        "copyright.identity.client-id", "copyright.identity.audience",
        "copyright.security.session-encryption-key", "copyright.tsa.trust-pem",
        "copyright.mail.from", "copyright.stripe.secret-key", "copyright.stripe.webhook-secret")) {
      required(env, key);
    }
    for (var key : List.of(
        "copyright.identity.issuer", "copyright.identity.jwk-uri", "copyright.identity.callback-uri",
        "copyright.tsa.url", "copyright.transfer.invitation-url")) {
      var value = required(env, key);
      URI uri;
      try {
        uri = URI.create(value);
      } catch (IllegalArgumentException malformed) {
        throw invalid(key);
      }
      if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
          || uri.getUserInfo() != null || uri.getFragment() != null) {
        throw invalid(key);
      }
    }
    if (required(env, "copyright.storage.staging-bucket")
        .equals(required(env, "copyright.storage.vault-bucket"))) {
      throw new IllegalStateException("Staging and vault buckets must be distinct");
    }
    for (var key : List.of("server.servlet.session.cookie.secure", "copyright.stripe.live")) {
      if (!Boolean.TRUE.equals(env.getProperty(key, Boolean.class))) throw invalid(key);
    }
    String stripe = required(env, "copyright.stripe.secret-key");
    if (!(stripe.startsWith("sk_live_") || stripe.startsWith("rk_live_"))) {
      throw invalid("copyright.stripe.secret-key");
    }
    if (!required(env, "copyright.stripe.webhook-secret").startsWith("whsec_")) {
      throw invalid("copyright.stripe.webhook-secret");
    }
    if (!"https://api.stripe.com".equals(
        env.getProperty("copyright.stripe.api-base", "https://api.stripe.com"))) {
      throw invalid("copyright.stripe.api-base");
    }
  }

  private static String required(Environment env, String key) {
    String value = env.getProperty(key);
    if (value == null || value.isBlank() || value.startsWith("unconfigured_")) throw invalid(key);
    return value;
  }

  private static IllegalStateException invalid(String key) {
    return new IllegalStateException("Missing or invalid production setting " + key);
  }
}
