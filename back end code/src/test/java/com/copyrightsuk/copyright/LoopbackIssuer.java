package com.copyrightsuk.copyright;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.*;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.*;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

/** A test realm with ephemeral keys. Only its public key is served over loopback. */
final class LoopbackIssuer implements AutoCloseable {
  private final RSAKey key;
  private final HttpServer server;

  LoopbackIssuer() throws Exception {
    key = new RSAKeyGenerator(2048).keyID(UUID.randomUUID().toString()).generate();
    var jwks = new JWKSet(key.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/protocol/openid-connect/certs", exchange -> {
      try (exchange) {
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, jwks.length);
        exchange.getResponseBody().write(jwks);
      }
    });
    server.start();
  }

  String url() {
    return "http://127.0.0.1:" + server.getAddress().getPort();
  }

  String token(String subject, String role) throws JOSEException {
    var now = Instant.now();
    var claims = new JWTClaimsSet.Builder()
        .issuer(url()).subject(subject).audience("copyright-service")
        .issueTime(Date.from(now)).expirationTime(Date.from(now.plusSeconds(600)))
        .claim("email", subject + "@example.test").claim("email_verified", true)
        .claim("name", "Local Author").claim("sid", UUID.randomUUID().toString())
        .claim("realm_access", Map.of("roles", List.of(role))).build();
    var header = new JWSHeader.Builder(JWSAlgorithm.RS256)
        .keyID(key.getKeyID()).type(JOSEObjectType.JWT).build();
    var jwt = new SignedJWT(header, claims);
    jwt.sign(new RSASSASigner(key));
    return jwt.serialize();
  }

  public void close() {
    server.stop(0);
  }
}
