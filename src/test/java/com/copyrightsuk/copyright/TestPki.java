package com.copyrightsuk.copyright;

import java.math.BigInteger;
import java.nio.file.*;
import java.security.*;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.util.*;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.*;
import org.bouncycastle.cert.X509v2CRLBuilder;
import org.bouncycastle.cert.jcajce.*;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

/** Disposable CA hierarchy. Private keys never leave memory. */
public final class TestPki {
  private final Instant now = Instant.now();
  public final KeyPair rootKey = generate();
  public final KeyPair issuerKey = generate();
  public final KeyPair leafKey = generate();
  public final X509Certificate root = issue("Root", rootKey, null, rootKey, null, -7200, 7200);
  public final X509Certificate issuer = issue("Issuer", issuerKey, root, rootKey, null, -3600, 3600);
  public final X509Certificate document = leaf(KeyPurposeId.id_kp_documentSigning, -600, 1800);
  public final X509Certificate timestamp = leaf(KeyPurposeId.id_kp_timeStamping, -600, 1800);

  public TestPki() throws Exception {}

  private static KeyPair generate() throws Exception {
    var generator = KeyPairGenerator.getInstance("RSA");
    generator.initialize(2048);
    return generator.generateKeyPair();
  }

  public static ContentSigner signer(KeyPair key) throws Exception {
    return new JcaContentSignerBuilder("SHA256withRSA").build(key.getPrivate());
  }

  private static X500Name name(X509Certificate certificate) {
    return X500Name.getInstance(certificate.getSubjectX500Principal().getEncoded());
  }

  public X509Certificate leaf(KeyPurposeId purpose, long from, long until) throws Exception {
    return issue("Signer", leafKey, issuer, issuerKey, purpose, from, until);
  }

  private X509Certificate issue(String cn, KeyPair keys, X509Certificate parent, KeyPair signing,
      KeyPurposeId purpose, long from, long until) throws Exception {
    var subject = new X500Name("CN=Local " + cn);
    var serial = new BigInteger(120, new SecureRandom()).add(BigInteger.ONE);
    var builder = new JcaX509v3CertificateBuilder(parent == null ? subject : name(parent), serial,
        date(from), date(until), subject, keys.getPublic());
    builder.addExtension(Extension.basicConstraints, true, new BasicConstraints(purpose == null));
    builder.addExtension(Extension.keyUsage, true, new KeyUsage(purpose == null
        ? KeyUsage.keyCertSign | KeyUsage.cRLSign : KeyUsage.digitalSignature));
    if (purpose != null) builder.addExtension(Extension.extendedKeyUsage, true,
        new ExtendedKeyUsage(purpose));
    return new JcaX509CertificateConverter().getCertificate(builder.build(signer(signing)));
  }

  private Date date(long seconds) {
    return Date.from(now.plusSeconds(seconds));
  }

  private static String pem(String label, byte[] bytes) {
    return "-----BEGIN " + label + "-----\n" + Base64.getMimeEncoder().encodeToString(bytes)
        + "\n-----END " + label + "-----\n";
  }

  public static String certificates(Path path, X509Certificate... chain) throws Exception {
    var data = new StringBuilder();
    for (var cert : chain) data.append(pem("CERTIFICATE", cert.getEncoded()));
    return Files.writeString(path, data).toString();
  }

  public String crl(X509Certificate ca, KeyPair signing, X509Certificate revoked, long until)
      throws Exception {
    var builder = new X509v2CRLBuilder(name(ca), date(-300));
    builder.setNextUpdate(date(until));
    if (revoked != null) builder.addCRLEntry(revoked.getSerialNumber(), date(-60), 1);
    return pem("X509 CRL", builder.build(signer(signing)).getEncoded());
  }

  public Path lists(Path file, X509Certificate revoked) throws Exception {
    return Files.writeString(file, crl(root, rootKey, issuer.equals(revoked) ? issuer : null, 1800)
        + crl(issuer, issuerKey, issuer.equals(revoked) ? null : revoked, 1800));
  }
}
