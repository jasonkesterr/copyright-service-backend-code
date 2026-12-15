package com.copyrightsuk.copyright.shared.config;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class ProductionChecksTest {
  private MockEnvironment environment() {
    MockEnvironment env = new MockEnvironment();
    env.setActiveProfiles("prod");
    for (String key : List.of(
        "spring.datasource.password", "copyright.storage.kms-key", "copyright.signing.kms-key",
        "copyright.signing.trust-pem", "copyright.signing.crl-pem", "copyright.tsa.crl-pem",
        "copyright.signing.certificate-pem", "copyright.identity.client-secret",
        "copyright.identity.client-id", "copyright.identity.audience",
        "copyright.security.session-encryption-key", "copyright.tsa.trust-pem",
        "copyright.mail.from", "copyright.storage.staging-bucket", "copyright.storage.vault-bucket")) {
      env.setProperty(key, UUID.randomUUID().toString());
    }
    for (String key : List.of(
        "copyright.identity.issuer", "copyright.identity.jwk-uri", "copyright.identity.callback-uri",
        "copyright.tsa.url", "copyright.transfer.invitation-url")) {
      env.setProperty(key, "https://provider.example.test/path");
    }
    return env.withProperty("copyright.stripe.secret-key", "rk_live_" + UUID.randomUUID())
        .withProperty("copyright.stripe.webhook-secret", "whsec_" + UUID.randomUUID())
        .withProperty("copyright.stripe.live", "true")
        .withProperty("server.servlet.session.cookie.secure", "true");
  }

  @Test
  void checksProductionConfigurationWithoutCallingProviders() {
    var env = environment();
    assertDoesNotThrow(() -> ProductionChecks.validate(env));
    env.setActiveProfiles("prod", "local");
    assertThrows(IllegalStateException.class, () -> ProductionChecks.validate(env));
    var sameBucket = environment().withProperty("copyright.storage.staging-bucket", "same")
        .withProperty("copyright.storage.vault-bucket", "same");
    assertThrows(IllegalStateException.class, () -> ProductionChecks.validate(sameBucket));
    assertThrows(IllegalStateException.class, () -> ProductionChecks.validate(new MockEnvironment()));
  }

  @Test
  void rejectsUnsafeValuesWithoutEchoingSecrets() {
    for (var value : List.of("http://provider.test", "https:missing-host", "https://user@host",
        "https://provider.test/#fragment", "bad uri")) {
      var env = environment().withProperty("copyright.identity.issuer", value);
      var error = assertThrows(IllegalStateException.class, () -> ProductionChecks.validate(env));
      assertFalse(error.getMessage().contains(value));
    }
    for (var key : List.of("copyright.stripe.secret-key", "copyright.stripe.webhook-secret",
        "copyright.stripe.api-base", "copyright.stripe.live", "server.servlet.session.cookie.secure")) {
      var env = environment().withProperty(key, "false");
      assertThrows(IllegalStateException.class, () -> ProductionChecks.validate(env));
    }
    for (var value : List.of(" ", "unconfigured_" + UUID.randomUUID())) {
      for (var setting : List.of("copyright.storage.kms-key", "copyright.signing.trust-pem",
          "copyright.signing.crl-pem", "copyright.tsa.crl-pem", "copyright.tsa.trust-pem")) {
        var env = environment().withProperty(setting, value);
        assertThrows(IllegalStateException.class, () -> ProductionChecks.validate(env));
      }
    }
  }
}
