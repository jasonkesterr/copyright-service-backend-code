package com.copyrightsuk.copyright;

import static org.junit.jupiter.api.Assertions.*;

import com.copyrightsuk.copyright.account.api.dto.request.AccountRequests.*;
import com.copyrightsuk.copyright.account.infrastructure.adapter.KeycloakIdentityAdapter;
import com.copyrightsuk.copyright.evidence.infrastructure.adapter.PdfCertificateSigner;
import com.copyrightsuk.copyright.payment.infrastructure.adapter.StripeGateway;
import com.copyrightsuk.copyright.shared.exception.ApiException;
import com.copyrightsuk.copyright.shared.utility.PdfDocuments;
import com.copyrightsuk.copyright.upload.infrastructure.adapter.ClamAvScanner;
import com.sun.net.httpserver.HttpServer;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.apache.pdfbox.Loader;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;

class AdapterTest {
  HttpServer server;
  String base;
  volatile int status = 200;
  volatile String response = "{}";
  volatile String key, body, path, account;

  @BeforeEach
  void start() throws Exception {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/",
        exchange -> {
          try (exchange) {
            key = exchange.getRequestHeaders().getFirst("Idempotency-Key");
            account = exchange.getRequestHeaders().getFirst("Stripe-Account");
            body =
                new String(
                    exchange.getRequestBody().readAllBytes(),
                    java.nio.charset.StandardCharsets.UTF_8);
            path = exchange.getRequestURI().getPath();
            var data = response.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, status == 204 ? -1 : data.length);
            if (status != 204) exchange.getResponseBody().write(data);
          }
        });
    server.start();
    base = "http://127.0.0.1:" + server.getAddress().getPort();
  }

  @AfterEach
  void stop() {
    server.stop(0);
  }

  @Test
  void paymentProviderConstraints() {
    var gateway = new StripeGateway(UUID.randomUUID().toString(), base, "acct_test", false);
    response =
        """
        {"object":"payment_intent","id":"pi_1","amount":130,"currency":"gbp","livemode":false,"status":"requires_payment_method","metadata":{"orderId":"o","ownerId":"a"}}
        """;
    assertEquals("pi_1", gateway.create("o", "a", 130).id());
    assertEquals("order:o", key);
    assertTrue(body.contains("amount=130"));
    assertEquals("acct_test", account);
    assertEquals("gbp", gateway.retrieve("pi_1").currency());
    assertNull(key);
    response = response.replace("requires_payment_method", "canceled");
    assertEquals("canceled", gateway.cancel("pi_1", "cancel-key").status());
    assertEquals("cancel-key", key);
    response = response.replace("false", "true");
    assertEquals(409, assertThrows(ApiException.class, () -> gateway.retrieve("pi_1")).status());
    response = "{\"object\":\"refund\",\"id\":\"re_a\",\"status\":\"pending\"}";
    assertEquals(
        503,
        assertThrows(ApiException.class, () -> gateway.refund("pi_1", 130, "refund-key")).status());
    response = response.replace("pending", "succeeded");
    assertEquals("re_a", gateway.refund("pi_1", 130, "refund-key"));
    assertEquals("refund-key", key);
    response = "{\"error\":{\"type\":\"invalid_request_error\",\"message\":\"Invalid state\"}}";
    status = 400;
    assertEquals(
        409, assertThrows(ApiException.class, () -> gateway.cancel("pi_1", "cancel-key")).status());
    assertThrows(ApiException.class, () -> gateway.create("o", "a", 130));
    assertThrows(ApiException.class, () -> gateway.retrieve("pi_1"));
    assertThrows(ApiException.class, () -> gateway.refund("pi_1", 130, "refund-key"));
  }

  @Test
  void authenticationContract() {
    var idp = new KeycloakIdentityAdapter(base, "local", UUID.randomUUID().toString());
    var login = new Login("user@example.test", UUID.randomUUID().toString());
    response = "{\"accountId\":\"a\",\"status\":\"PENDING_VERIFICATION\"}";
    assertEquals(
        "a",
        idp.register(new Register(login.email(), login.password(), "Author", null)).accountId());
    response = "{\"status\":\"MFA_REQUIRED\",\"challengeId\":\"c\",\"expiresIn\":60}";
    assertEquals("c", idp.login(login).challengeId());
    response =
        "{\"status\":\"AUTHENTICATED\",\"tokens\":{\"accessToken\":\"access\",\"refreshToken\":\"refresh\",\"expiresIn\":60}}";
    assertEquals(60, idp.verifyMfa(new Mfa("c", "123456")).tokens().expiresIn());
    status = 204;
    idp.verifyEmail(new Verify("t"));
    idp.requestReset(new ResetRequest(login.email()));
    idp.confirmReset(new ResetConfirm("x", login.password()));
    idp.logout("r");
    assertEquals("/protocol/openid-connect/logout", path);
    status = 200;
    response = "{\"access_token\":\"a\",\"refresh_token\":\"r\",\"expires_in\":60}";
    assertEquals("r", idp.refresh("x").refreshToken());
    assertTrue(body.contains("grant_type=refresh_token"));
    assertEquals("a", idp.exchange("code", "verifier", "callback").accessToken());
    assertTrue(body.contains("code_verifier=verifier"));
    response = "{}";
    assertThrows(ApiException.class, () -> idp.refresh("x"));
    for (int code : new int[] {400, 401, 409, 410, 422, 429, 500}) {
      status = code;
      assertEquals(
          code == 500 ? 503 : code,
          assertThrows(ApiException.class, () -> idp.login(login)).status());
      assertEquals(
          code == 400 || code == 401 ? 401 : 503,
          assertThrows(ApiException.class, () -> idp.refresh("r")).status());
    }
    assertThrows(ApiException.class, () -> idp.logout("r"));
  }

  @Test
  void antivirusProtocol(@TempDir Path temp) throws Exception {
    var file = temp.resolve("test");
    byte[] content = new byte[76000];
    new Random(2).nextBytes(content);
    Files.write(file, content);
    for (var reply : List.of("stream: OK", "stream: Test FOUND", "stream: ERROR")) {
      try (var socket = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
          var threads = Executors.newVirtualThreadPerTaskExecutor()) {
        socket.setSoTimeout(5000);
        var receiver =
            threads.submit(
                () -> {
                  try (var s = socket.accept()) {
                    var in = new DataInputStream(s.getInputStream());
                    assertEquals("zINSTREAM\0", new String(in.readNBytes(10)));
                    var out = new ByteArrayOutputStream();
                    for (int n; (n = in.readInt()) > 0; ) out.write(in.readNBytes(n));
                    s.getOutputStream().write((reply + "\0").getBytes());
                    return out.toByteArray();
                  }
                });
        var scanner = new ClamAvScanner("127.0.0.1", socket.getLocalPort());
        if (reply.endsWith("OK")) scanner.check(file);
        else
          assertEquals(
              reply.endsWith("FOUND") ? 422 : 503,
              assertThrows(ApiException.class, () -> scanner.check(file)).status());
        assertArrayEquals(content, receiver.get(5, TimeUnit.SECONDS));
      }
    }
  }

  @Test
  void detachedPdfSignature(@TempDir Path temp) throws Exception {
    String store = temp.resolve("signer.p12").toString(), password = UUID.randomUUID().toString();
    var process =
        new ProcessBuilder(
                System.getProperty("java.home") + "/bin/keytool",
                "-genkeypair",
                "-keyalg",
                "RSA",
                "-alias",
                "local",
                "-dname",
                "CN=Test",
                "-storetype",
                "PKCS12",
                "-keystore",
                store,
                "-storepass",
                password)
            .start();
    assertEquals(0, process.waitFor());
    var signer =
        new PdfCertificateSigner(new MockEnvironment(), "", "", store, password, "eu-west-2");
    var pdf = signer.sign(PdfDocuments.create("Certificate", Collections.nCopies(65, "Original")));
    try (var doc = Loader.loadPDF(pdf)) {
      assertEquals(2, doc.getNumberOfPages());
      var sig = doc.getSignatureDictionaries().getFirst();
      var cms =
          new org.bouncycastle.cms.CMSSignedData(
              new org.bouncycastle.cms.CMSProcessableByteArray(sig.getSignedContent(pdf)),
              new org.bouncycastle.asn1.ASN1InputStream(sig.getContents(pdf))
                  .readObject()
                  .getEncoded());
      var cert = cms.getCertificates().getMatches(null).iterator().next();
      assertTrue(
          cms.getSignerInfos()
              .getSigners()
              .iterator()
              .next()
              .verify(
                  new org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder()
                      .build(cert)));
    }
    assertThrows(
        IllegalArgumentException.class,
        () ->
            new PdfCertificateSigner(
                new MockEnvironment(), "", "", store, "incorrect", "eu-west-2"));
  }
}
