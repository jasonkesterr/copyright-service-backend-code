package com.copyrightsuk.copyright.evidence.infrastructure.adapter;

import com.copyrightsuk.copyright.evidence.domain.repository.TimestampAuthority;
import com.copyrightsuk.copyright.shared.exception.ApiException;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.security.cert.*;
import java.util.*;
import org.bouncycastle.asn1.nist.NISTObjectIdentifiers;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder;
import org.bouncycastle.tsp.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class Rfc3161TimestampAuthority implements TimestampAuthority {
  private final URI endpoint;
  private final OfflineCertificateTrust trust;
  private final HttpClient client;

  public Rfc3161TimestampAuthority(
      @Value("${copyright.tsa.url}") URI endpoint,
      @Value("${copyright.tsa.trust-pem}") String pem, Environment environment) {
    this.endpoint = endpoint;
    this.client =
        HttpClient.newBuilder()
            .connectTimeout(java.time.Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    try {
      this.trust = new OfflineCertificateTrust(pem, environment.matchesProfiles("prod")
          ? Path.of(environment.getRequiredProperty("copyright.tsa.crl-pem")) : null);
    } catch (Exception e) {
      throw new IllegalArgumentException("Invalid TSA trust configuration", e);
    }
  }

  @Override
  public byte[] timestamp(byte[] digest) {
    try {
      if (digest.length != 32) throw ApiException.unavailable();
      var generator = new TimeStampRequestGenerator();
      generator.setCertReq(true);
      var request =
          generator.generate(
              NISTObjectIdentifiers.id_sha256,
              digest,
              new java.math.BigInteger(160, new java.security.SecureRandom()));
      var response =
          client.send(
              HttpRequest.newBuilder(endpoint)
                  .timeout(java.time.Duration.ofSeconds(20))
                  .header("Content-Type", "application/timestamp-query")
                  .header("Accept", "application/timestamp-reply")
                  .POST(HttpRequest.BodyPublishers.ofByteArray(request.getEncoded()))
                  .build(),
              HttpResponse.BodyHandlers.ofInputStream());
      byte[] encoded;
      try (var body = response.body()) {
        encoded = body.readNBytes(1048577);
      }
      var type = response.headers().firstValue("Content-Type").orElse("").split(";", 2)[0].trim();
      if (response.statusCode() != 200 || encoded.length > 1048576
          || !"application/timestamp-reply".equalsIgnoreCase(type))
        throw ApiException.unavailable();
      var timestamp = new TimeStampResponse(encoded);
      timestamp.validate(request);
      var token = timestamp.getTimeStampToken();
      if (token == null) throw ApiException.unavailable();
      var matches = token.getCertificates().getMatches(token.getSID());
      if (matches.size() != 1) throw ApiException.unavailable();
      var holder = (org.bouncycastle.cert.X509CertificateHolder) matches.iterator().next();
      token.validate(new JcaSimpleSignerInfoVerifierBuilder().build(holder));
      var converter = new JcaX509CertificateConverter();
      var leaf = converter.getCertificate(holder);
      var certificates = new ArrayList<X509Certificate>();
      for (var h : token.getCertificates().getMatches(null))
        certificates.add(converter.getCertificate(h));
      trust.validate(leaf, certificates, token.getTimeStampInfo().getGenTime());
      return token.getEncoded();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw ApiException.unavailable();
    } catch (Exception e) {
      if (e instanceof ApiException a) throw a;
      throw ApiException.unavailable();
    }
  }
}
