package com.copyrightsuk.copyright;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.copyrightsuk.copyright.LocalAwsEndpoint.Reply;
import com.copyrightsuk.copyright.evidence.infrastructure.adapter.PdfCertificateSigner;
import com.copyrightsuk.copyright.shared.exception.ApiException;
import com.copyrightsuk.copyright.shared.utility.PdfDocuments;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.pdfbox.Loader;
import org.bouncycastle.asn1.*;
import org.bouncycastle.asn1.nist.NISTObjectIdentifiers;
import org.bouncycastle.asn1.x509.AlgorithmIdentifier;
import org.bouncycastle.asn1.x509.DigestInfo;
import org.bouncycastle.cms.*;
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;
import software.amazon.awssdk.services.kms.KmsClient;
import software.amazon.awssdk.services.kms.KmsClientBuilder;

class KmsSigningTest {
  private static final String KEY = "alias/local-test";
  private static final String ALGORITHM = "RSASSA_PKCS1_V1_5_SHA_256";

  @Test
  void signsDigestAndRejectsInvalidKeyAndProviderFailures(@TempDir Path dir) throws Exception {
    var pki = new TestPki();
    var keys = pki.leafKey;
    var cert = pki.document;
    var pem = TestPki.certificates(dir.resolve("signer.pem"), cert, pki.issuer);
    var roots = TestPki.certificates(dir.resolve("ca.pem"), pki.root);
    var crls = pki.lists(dir.resolve("lists.pem"), null);
    var publicKeys = new AtomicInteger();
    var signatures = new AtomicInteger();
    var environment = new MockEnvironment()
        .withProperty("copyright.signing.trust-pem", roots)
        .withProperty("copyright.signing.crl-pem", crls.toString());
    environment.setActiveProfiles("prod");
    try (var endpoint = new LocalAwsEndpoint("kms", "/", (headers, request) -> {
      assertEquals(KEY, request.path("KeyId").asString());
      String target = headers.getFirst("X-Amz-Target");
      if ("TrentService.GetPublicKey".equals(target)) {
        int index = publicKeys.incrementAndGet();
        var key = index == 2 ? pki.rootKey.getPublic() : keys.getPublic();
        return new Reply(200, Map.of("KeyId", KEY, "PublicKey", key.getEncoded(),
            "KeyUsage", index == 3 ? "ENCRYPT_DECRYPT" : "SIGN_VERIFY",
            "SigningAlgorithms", index == 4 ? List.of("RSASSA_PSS_SHA_256") : List.of(ALGORITHM)));
      }
      assertEquals("TrentService.Sign", target);
      assertEquals("DIGEST", request.path("MessageType").asString());
      assertEquals(ALGORITHM, request.path("SigningAlgorithm").asString());
      byte[] digest = Base64.getDecoder().decode(request.path("Message").asString());
      assertEquals(32, digest.length, "Only a SHA-256 digest should reach the signing service");
      int call = signatures.incrementAndGet();
      if (call == 3) return new Reply(400, Map.of("__type", "AccessDeniedException"));
      // KMS DIGEST mode applies PKCS#1 padding to DigestInfo without hashing it again.
      var info = new DigestInfo(
          new AlgorithmIdentifier(NISTObjectIdentifiers.id_sha256, DERNull.INSTANCE), digest);
      var rsa = Signature.getInstance("NONEwithRSA");
      rsa.initSign(keys.getPrivate());
      rsa.update(info.getEncoded());
      byte[] signature = rsa.sign();
      if (call == 2) signature[0] ^= 1;
      return new Reply(200, Map.of("KeyId", KEY, "SigningAlgorithm", ALGORITHM, "Signature", signature));
    });
        var client = KmsClient.builder().endpointOverride(endpoint.uri())
            .credentialsProvider(endpoint.credentials())
            .region(software.amazon.awssdk.regions.Region.EU_WEST_2).build();
        var factory = mockStatic(KmsClient.class)) {
      // Substitute only the client factory. All calls use the SDK over loopback.
      var builder = mock(KmsClientBuilder.class, RETURNS_SELF);
      when(builder.build()).thenReturn(client);
      factory.when(KmsClient::builder).thenReturn(builder);
      var signer = new PdfCertificateSigner(environment, pem, KEY, "", "", "eu-west-2");
      byte[] input = PdfDocuments.create("Test certificate", List.of("Fictional evidence"));
      var signed = signer.sign(input);
      try (var doc = Loader.loadPDF(signed)) {
        assertEquals(1, doc.getSignatureDictionaries().size());
        var signature = doc.getSignatureDictionaries().getFirst();
        byte[] content = signature.getSignedContent(signed);
        try (var stream = new ASN1InputStream(signature.getContents(signed))) {
          byte[] encoded = stream.readObject().getEncoded();
          var cms = new CMSSignedData(new CMSProcessableByteArray(content), encoded);
          var verifier = new JcaSimpleSignerInfoVerifierBuilder().build(cert);
          assertTrue(cms.getSignerInfos().getSigners().iterator().next().verify(verifier));
          content[0] ^= 1;
          var changed = new CMSSignedData(new CMSProcessableByteArray(content), encoded);
          assertThrows(CMSSignerDigestMismatchException.class,
              () -> changed.getSignerInfos().getSigners().iterator().next().verify(verifier));
        }
      }
      assertEquals(503, assertThrows(ApiException.class, () -> signer.sign(input)).status());
      assertEquals(503, assertThrows(ApiException.class, () -> signer.sign(input)).status());
      var mismatch = assertThrows(IllegalArgumentException.class,
          () -> new PdfCertificateSigner(environment, pem, KEY, "", "", "eu-west-2"));
      assertEquals("Signing certificate does not match KMS key", mismatch.getCause().getMessage());
      for (int i = 0; i < 2; i++) {
        assertThrows(IllegalArgumentException.class,
            () -> new PdfCertificateSigner(environment, pem, KEY, "", "", "eu-west-2"));
      }
      pki.lists(crls, cert);
      assertEquals(503, assertThrows(ApiException.class, () -> signer.sign(input)).status());
      assertThrows(IllegalArgumentException.class,
          () -> new PdfCertificateSigner(environment, pem, KEY, "", "", "eu-west-2"));
      assertEquals(4, publicKeys.get());
      assertEquals(3, signatures.get());
    }
  }
}
