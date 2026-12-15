package com.copyrightsuk.copyright.evidence.infrastructure.adapter;

import static com.copyrightsuk.copyright.TestPki.certificates;
import static org.junit.jupiter.api.Assertions.*;

import com.copyrightsuk.copyright.TestPki;
import java.io.IOException;
import java.nio.file.*;
import java.security.GeneralSecurityException;
import java.security.cert.*;
import java.util.*;
import org.bouncycastle.asn1.x509.KeyPurposeId;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CertificateTrustTest {
  private TestPki pki;
  private List<X509Certificate> chain;
  private String roots;
  private Path lists;
  private OfflineCertificateTrust trust;

  @BeforeAll
  void createHierarchy() throws Exception {
    pki = new TestPki();
    chain = List.of(pki.document, pki.issuer);
  }

  @BeforeEach
  void configure(@TempDir Path dir) throws Exception {
    roots = certificates(dir.resolve("roots.pem"), pki.root);
    lists = pki.lists(dir.resolve("revocations.pem"), null);
    trust = new OfflineCertificateTrust(roots, lists);
  }

  @Test
  void requiresAnIndependentCaAndCompletePath() throws Exception {
    trust.validateDocument(chain);
    assertThrows(GeneralSecurityException.class, () -> trust.validateDocument(List.of(pki.document)));
    assertThrows(CertificateException.class, () -> trust.validateDocument(List.of(pki.issuer)));
    certificates(Path.of(roots), pki.document);
    assertThrows(CertificateException.class, () -> new OfflineCertificateTrust(roots, lists));
    var unrelated = new TestPki();
    certificates(Path.of(roots), unrelated.root);
    var other = new OfflineCertificateTrust(roots, lists);
    assertThrows(GeneralSecurityException.class,
        () -> other.validateDocument(List.of(pki.document, pki.issuer, pki.root)));
  }

  @Test
  void rejectsWrongPurposeAndInvalidDates() throws Exception {
    for (var invalid : List.of(pki.timestamp,
        pki.leaf(KeyPurposeId.id_kp_serverAuth, -60, 600),
        pki.leaf(KeyPurposeId.id_kp_documentSigning, -600, -60),
        pki.leaf(KeyPurposeId.id_kp_documentSigning, 600, 1200))) {
      assertThrows(GeneralSecurityException.class,
          () -> trust.validateDocument(List.of(invalid, pki.issuer)));
    }
    assertThrows(CertificateException.class,
        () -> trust.validate(pki.document, chain, new Date(0)));
  }

  @Test
  void rejectsRevokedLeafOrIntermediateAndAcceptsUpdatedLists() throws Exception {
    for (var cert : chain) {
      pki.lists(lists, cert);
      assertThrows(GeneralSecurityException.class, () -> trust.validateDocument(chain));
    }
    pki.lists(lists, pki.timestamp);
    trust.validateDocument(chain);
  }

  @Test
  void rejectsMissingExpiredIncompleteOrIncorrectlySignedLists() throws Exception {
    String rootList = pki.crl(pki.root, pki.rootKey, null, 1200);
    for (var bad : List.of("", rootList, rootList + pki.crl(pki.issuer, pki.issuerKey, null, -10),
        rootList + pki.crl(pki.issuer, pki.rootKey, null, 1200))) {
      Files.writeString(lists, bad);
      assertThrows(GeneralSecurityException.class, () -> trust.validateDocument(chain));
    }
    Files.delete(lists);
    assertThrows(IOException.class, () -> trust.validateDocument(chain));
  }
}
