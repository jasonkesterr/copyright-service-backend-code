package com.copyrightsuk.copyright.evidence.infrastructure.adapter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.Security;
import java.security.cert.*;
import java.util.*;
import org.bouncycastle.asn1.x509.KeyPurposeId;

/** Only explicitly configured CAs may anchor an evidence chain. Never fetch issuer data. */
final class OfflineCertificateTrust {
  private final Set<TrustAnchor> roots = new HashSet<>();
  private final Path revocations;

  OfflineCertificateTrust(String anchors, Path revocations)
      throws GeneralSecurityException, IOException {
    this.revocations = revocations;
    checkOfflineSettings();
    for (var ca : certificates(anchors)) {
      ca.checkValidity();
      var usage = ca.getKeyUsage();
      if (ca.getBasicConstraints() < 0 || (usage != null && !usage[5]))
        throw new CertificateException("Trust bundle must contain issuing CAs only");
      roots.add(new TrustAnchor(ca, null));
    }
    if (roots.isEmpty()) throw new CertificateException("Missing trusted CA");
    if (revocations != null) currentCrls(new Date());
  }

  static List<X509Certificate> certificates(String pem) throws IOException, CertificateException {
    try (var input = Files.newInputStream(Path.of(pem))) {
      return CertificateFactory.getInstance("X.509").generateCertificates(input).stream()
          .map(X509Certificate.class::cast).toList();
    }
  }

  // JDK 25's implicit SUN PKIX checker uses only supplied CRLs under these settings.
  private static void checkOfflineSettings() throws CertificateException {
    if (Boolean.getBoolean("com.sun.security.enableAIAcaIssuers")
        || Boolean.getBoolean("com.sun.security.enableCRLDP")
        || Boolean.parseBoolean(Security.getProperty("ocsp.enable"))
        || Boolean.parseBoolean(Security.getProperty("com.sun.security.onlyCheckRevocationOfEECert")))
      throw new CertificateException("Require offline PKIX checks for the entire chain");
  }

  private List<X509CRL> currentCrls(Date now) throws IOException, GeneralSecurityException {
    try (var input = Files.newInputStream(revocations)) {
      var lists = CertificateFactory.getInstance("X.509").generateCRLs(input).stream()
          .map(X509CRL.class::cast).toList();
      if (lists.isEmpty()) throw new CRLException("Missing revocation lists");
      for (var crl : lists) {
        if (crl.getThisUpdate().after(now) || crl.getNextUpdate() == null
            || !crl.getNextUpdate().after(now))
          throw new CRLException("Revocation list outside its validity period");
      }
      return lists;
    }
  }

  void validateDocument(List<X509Certificate> chain) throws GeneralSecurityException, IOException {
    var leaf = chain.getFirst();
    var purposes = leaf.getExtendedKeyUsage();
    if (!"RSA".equals(leaf.getPublicKey().getAlgorithm())
        || (purposes != null && !purposes.contains(KeyPurposeId.id_kp_documentSigning.getId())))
      throw new CertificateException("Expected an RSA document signing certificate");
    validate(leaf, chain, new Date());
  }

  // The RFC 3161 adapter also checks the exclusive timestamp EKU via TimeStampToken.validate.
  void validate(X509Certificate leaf, List<X509Certificate> certificates, Date signedAt)
      throws GeneralSecurityException, IOException {
    checkOfflineSettings();
    var usage = leaf.getKeyUsage();
    if (leaf.getBasicConstraints() >= 0 || (usage != null && !usage[0] && !usage[1]))
      throw new CertificateException("Expected a signing end entity");
    var now = new Date();
    var selector = new X509CertSelector();
    selector.setCertificate(leaf);
    var parameters = new PKIXBuilderParameters(roots, selector);
    parameters.setDate(now);
    parameters.setRevocationEnabled(revocations != null);
    var material = new ArrayList<Object>(certificates);
    if (revocations != null) material.addAll(currentCrls(now));
    parameters.addCertStore(
        CertStore.getInstance("Collection", new CollectionCertStoreParameters(material)));
    var result = (PKIXCertPathBuilderResult)
        CertPathBuilder.getInstance("PKIX", "SUN").build(parameters);
    var root = result.getTrustAnchor().getTrustedCert();
    root.checkValidity(now);
    root.checkValidity(signedAt);
    for (var cert : result.getCertPath().getCertificates())
      ((X509Certificate) cert).checkValidity(signedAt);
  }
}
