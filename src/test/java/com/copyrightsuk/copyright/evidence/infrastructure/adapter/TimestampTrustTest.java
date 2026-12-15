package com.copyrightsuk.copyright.evidence.infrastructure.adapter;

import static org.junit.jupiter.api.Assertions.*;

import com.copyrightsuk.copyright.TestPki;
import com.copyrightsuk.copyright.shared.exception.ApiException;
import com.sun.net.httpserver.HttpServer;
import java.math.BigInteger;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.nist.NISTObjectIdentifiers;
import org.bouncycastle.asn1.x509.AlgorithmIdentifier;
import org.bouncycastle.cert.jcajce.JcaCertStore;
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;
import org.bouncycastle.tsp.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;

class TimestampTrustTest {
  @Test
  void verifiesARealTokenAndRejectsReplayRevocationAndUntrustedCa(@TempDir Path dir)
      throws Exception {
    var pki = new TestPki();
    var roots = TestPki.certificates(dir.resolve("tsa.pem"), pki.root);
    var lists = pki.lists(dir.resolve("lists.pem"), null);
    var env = new MockEnvironment().withProperty("copyright.tsa.crl-pem", lists.toString());
    env.setActiveProfiles("prod");
    var digests = new JcaDigestCalculatorProviderBuilder().build();
    var signer = new JcaSignerInfoGeneratorBuilder(digests)
        .build(TestPki.signer(pki.leafKey), pki.timestamp);
    var tokens = new TimeStampTokenGenerator(signer,
        digests.get(new AlgorithmIdentifier(NISTObjectIdentifiers.id_sha256)),
        new ASN1ObjectIdentifier("1.2.3.4"));
    tokens.addCertificates(new JcaCertStore(List.of(pki.timestamp, pki.issuer)));
    var generator = new TimeStampResponseGenerator(tokens, TSPAlgorithms.ALLOWED);
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    var error = new AtomicReference<Throwable>();
    var replay = new AtomicReference<byte[]>();
    var mediaType = new AtomicReference<>("application/timestamp-reply");
    server.createContext("/", exchange -> {
      try (exchange) {
        var request = new TimeStampRequest(exchange.getRequestBody().readAllBytes());
        assertTrue(request.getCertReq());
        assertNotNull(request.getNonce());
        var response = replay.get();
        if (response == null) {
          response = generator.generateGrantedResponse(request, BigInteger.ONE, new Date()).getEncoded();
          replay.set(response);
        }
        exchange.getResponseHeaders().set("Content-Type", mediaType.get());
        exchange.sendResponseHeaders(200, response.length);
        exchange.getResponseBody().write(response);
      } catch (Throwable t) {
        error.set(t);
      }
    });
    server.start();
    try {
      var endpoint = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/");
      var tsa = new Rfc3161TimestampAuthority(endpoint, roots, env);
      byte[] digest = new byte[32];
      new Random(41).nextBytes(digest);
      var token = new TimeStampToken(new org.bouncycastle.cms.CMSSignedData(tsa.timestamp(digest)));
      assertArrayEquals(digest, token.getTimeStampInfo().getMessageImprintDigest());
      assertUnavailable(tsa, digest);
      replay.set(null);
      mediaType.set("text/html");
      assertUnavailable(tsa, digest);
      mediaType.set("application/timestamp-reply");
      replay.set(null);
      pki.lists(lists, pki.timestamp);
      assertUnavailable(tsa, digest);
      pki.lists(lists, null);
      replay.set(null);
      var other = new TestPki();
      var wrongRoots = TestPki.certificates(dir.resolve("other.pem"), other.root);
      assertUnavailable(new Rfc3161TimestampAuthority(endpoint, wrongRoots, env), digest);
      assertUnavailable(tsa, new byte[31]);
      replay.set(null);
      assertNotNull(new Rfc3161TimestampAuthority(endpoint, roots, new MockEnvironment())
          .timestamp(digest));
      Files.writeString(lists, "");
      assertThrows(IllegalArgumentException.class,
          () -> new Rfc3161TimestampAuthority(endpoint, roots, env));
    } finally {
      server.stop(0);
      if (error.get() != null) throw new AssertionError(error.get());
    }
  }

  private static void assertUnavailable(Rfc3161TimestampAuthority tsa, byte[] digest) {
    assertEquals(503, assertThrows(ApiException.class, () -> tsa.timestamp(digest)).status());
  }
}
