package com.copyrightsuk.copyright.evidence.infrastructure.adapter;

import com.copyrightsuk.copyright.evidence.domain.repository.CertificateSigner;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.security.cert.*;
import java.util.*;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.bouncycastle.cert.jcajce.JcaCertStore;
import org.bouncycastle.cms.*;
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder;
import org.bouncycastle.operator.*;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.services.kms.KmsClient;
import software.amazon.awssdk.services.kms.model.*;

@Component
public class PdfCertificateSigner implements CertificateSigner {
  private final List<X509Certificate> chain;
  private final PrivateKey privateKey;
  private final KmsClient kms;
  private final String keyId;
  private final OfflineCertificateTrust trust;

  public PdfCertificateSigner(
      Environment environment,
      @Value("${copyright.signing.certificate-pem:}") String certificate,
      @Value("${copyright.signing.kms-key:}") String keyId,
      @Value("${copyright.signing.pkcs12:}") String pkcs12,
      @Value("${copyright.signing.pkcs12-password:}") String password,
      @Value("${copyright.storage.region}") String region) {
    try {
      this.keyId = keyId;
      if (environment.matchesProfiles("prod")) {
        if (keyId.isBlank() || certificate.isBlank())
          throw new IllegalArgumentException("KMS signing key and certificate chain are required");
        this.chain = OfflineCertificateTrust.certificates(certificate);
        this.trust = new OfflineCertificateTrust(
            environment.getRequiredProperty("copyright.signing.trust-pem"),
            Path.of(environment.getRequiredProperty("copyright.signing.crl-pem")));
        trust.validateDocument(chain);
        this.kms =
            KmsClient.builder().region(software.amazon.awssdk.regions.Region.of(region)).build();
        this.privateKey = null;
        var key = kms.getPublicKey(r -> r.keyId(keyId));
        if (key.keyUsage() != KeyUsageType.SIGN_VERIFY
            || !key.signingAlgorithms().contains(SigningAlgorithmSpec.RSASSA_PKCS1_V1_5_SHA_256)
            || !MessageDigest.isEqual(key.publicKey().asByteArray(),
                chain.getFirst().getPublicKey().getEncoded()))
          throw new IllegalArgumentException("Signing certificate does not match KMS key");
      } else {
        this.trust = null;
        this.kms = null;
        var store = KeyStore.getInstance("PKCS12");
        try (var in = Files.newInputStream(Path.of(pkcs12))) {
          store.load(in, password.toCharArray());
        }
        String alias = store.aliases().nextElement();
        this.privateKey = (PrivateKey) store.getKey(alias, password.toCharArray());
        this.chain =
            Arrays.stream(store.getCertificateChain(alias)).map(c -> (X509Certificate) c).toList();
      }
      chain.getFirst().checkValidity();
    } catch (Exception e) {
      throw new IllegalArgumentException("Invalid evidence signing configuration", e);
    }
  }

  private ContentSigner signer() throws Exception {
    if (privateKey != null) return new JcaContentSignerBuilder("SHA256withRSA").build(privateKey);
    return new ContentSigner() {
      private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();

      public org.bouncycastle.asn1.x509.AlgorithmIdentifier getAlgorithmIdentifier() {
        return new DefaultSignatureAlgorithmIdentifierFinder().find("SHA256withRSA");
      }

      public OutputStream getOutputStream() {
        return bytes;
      }

      public byte[] getSignature() {
        try {
          byte[] hash = MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray());
          return kms.sign(
                  r ->
                      r.keyId(keyId)
                          .messageType(MessageType.DIGEST)
                          .signingAlgorithm(SigningAlgorithmSpec.RSASSA_PKCS1_V1_5_SHA_256)
                          .message(SdkBytes.fromByteArray(hash)))
              .signature()
              .asByteArray();
        } catch (Exception e) {
          throw new IllegalStateException("KMS signing failed", e);
        }
      }
    };
  }

  private byte[] cms(InputStream input) throws IOException {
    try {
      if (trust != null) trust.validateDocument(chain);
      else chain.getFirst().checkValidity();
      var generator = new CMSSignedDataGenerator();
      generator.addSignerInfoGenerator(
          new JcaSignerInfoGeneratorBuilder(new JcaDigestCalculatorProviderBuilder().build())
              .build(signer(), chain.getFirst()));
      generator.addCertificates(new JcaCertStore(chain));
      var bytes = input.readAllBytes();
      var signed = generator.generate(new CMSProcessableByteArray(bytes), false);
      for (var signature : signed.getSignerInfos().getSigners())
        if (!signature.verify(
            new org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder()
                .build(chain.getFirst())))
          throw new GeneralSecurityException("Generated signature did not verify");
      return signed.getEncoded();
    } catch (Exception e) {
      throw new IOException("Certificate signature failed", e);
    }
  }

  @Override
  public byte[] sign(byte[] pdf) {
    try (var doc = Loader.loadPDF(pdf);
        var output = new ByteArrayOutputStream()) {
      var signature = new PDSignature();
      signature.setFilter(PDSignature.FILTER_ADOBE_PPKLITE);
      signature.setSubFilter(PDSignature.SUBFILTER_ADBE_PKCS7_DETACHED);
      signature.setName("Copyrights UK");
      signature.setReason("Evidence registration certificate");
      signature.setSignDate(Calendar.getInstance(TimeZone.getTimeZone("UTC")));
      doc.addSignature(signature, this::cms);
      doc.saveIncremental(output);
      return output.toByteArray();
    } catch (IOException e) {
      throw com.copyrightsuk.copyright.shared.exception.ApiException.unavailable();
    }
  }
}
