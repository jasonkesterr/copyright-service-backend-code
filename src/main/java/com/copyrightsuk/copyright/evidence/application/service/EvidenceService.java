package com.copyrightsuk.copyright.evidence.application.service;

import com.copyrightsuk.copyright.audit.AuditApi;
import com.copyrightsuk.copyright.evidence.*;
import com.copyrightsuk.copyright.evidence.domain.repository.*;
import com.copyrightsuk.copyright.evidence.infrastructure.persistence.CertificateEntity;
import com.copyrightsuk.copyright.evidence.infrastructure.repository.CertificateRepository;
import com.copyrightsuk.copyright.orders.OrdersApi;
import com.copyrightsuk.copyright.registration.RegistrationApi;
import com.copyrightsuk.copyright.registration.RegistrationApi.FileReference;
import com.copyrightsuk.copyright.registration.api.dto.response.RegistrationResponses.Certificate;
import com.copyrightsuk.copyright.shared.config.BusinessPolicy;
import com.copyrightsuk.copyright.shared.exception.ApiException;
import com.copyrightsuk.copyright.shared.utility.*;
import com.copyrightsuk.copyright.upload.StorageApi;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
@Transactional
public class EvidenceService implements EvidenceApi {
  private final CertificateRepository certificates;
  private final RegistrationApi registrations;
  private final OrdersApi orders;
  private final StorageApi storage;
  private final TimestampAuthority tsa;
  private final CertificateSigner signer;
  private final BusinessPolicy policy;
  private final Clock clock;
  private final ObjectMapper json;
  private final AuditApi audit;

  public EvidenceService(
      CertificateRepository certificates,
      RegistrationApi registrations,
      OrdersApi orders,
      StorageApi storage,
      TimestampAuthority tsa,
      CertificateSigner signer,
      BusinessPolicy policy,
      Clock clock,
      ObjectMapper json,
      AuditApi audit) {
    this.certificates = certificates;
    this.registrations = registrations;
    this.orders = orders;
    this.storage = storage;
    this.tsa = tsa;
    this.signer = signer;
    this.policy = policy;
    this.clock = clock;
    this.json = json;
    this.audit = audit;
  }

  @org.springframework.context.event.EventListener
  public void retain(RegistrationApi.Renewed renewal) {
    for (var file : renewal.files())
      storage.extendRetention(file.bucket(), file.key(), file.storageVersion(), renewal.until());
    for (var certificate : certificates.findByRegistrationId(renewal.registrationId())) {
      storage.extendRetention(
          certificate.bucket,
          certificate.certificateKey,
          certificate.certificateVersion,
          renewal.until());
      storage.extendRetention(
          certificate.bucket,
          certificate.manifestKey,
          certificate.manifestVersion,
          renewal.until());
      storage.extendRetention(
          certificate.bucket,
          certificate.timestampKey,
          certificate.timestampVersion,
          renewal.until());
    }
  }

  @Override
  public void seal(String order, String itemId) {
    var item =
        orders.processing(order).stream()
            .filter(i -> i.id().equals(itemId))
            .findFirst()
            .orElseThrow(ApiException::missing);
    if (item.status().equals("COMPLETED")) return;
    if (!item.status().equals("PROCESSING"))
      throw ApiException.conflict("Evidence item is not processing");
    var r = registrations.detail(item.ownerId(), item.registrationId());
    var version = registrations.version(item.ownerId(), r.id(), item.versionId());
    if (version.status().equals("QUARANTINED"))
      throw ApiException.conflict("Quarantined evidence cannot be sealed");
    Instant retention =
        clock
            .instant()
            .atZone(ZoneOffset.UTC)
            .plusYears(
                Math.max(policy.retentionYears(), item.termYears() == null ? 0 : item.termYears()))
            .toInstant();
    if (r.expiresAt() != null && r.expiresAt().isAfter(retention)) retention = r.expiresAt();
    var current = registrations.files(item.ownerId(), item.versionId());
    if (current.size() != item.files().size()
        || !current.stream()
            .map(FileReference::id)
            .sorted()
            .toList()
            .equals(item.files().stream().map(FileReference::id).sorted().toList()))
      throw ApiException.conflict("Frozen file manifest changed");
    var sealed = new ArrayList<FileReference>();
    for (var f : current) {
      if (!Set.of("CLEAN", "SEALED").contains(f.status())
          || f.sha256() == null
          || f.sha512() == null) throw ApiException.conflict("Unverified evidence");
      var object =
          storage.lock(
              f.bucket(),
              f.key(),
              f.storageVersion(),
              "evidence/" + item.versionId() + "/" + f.id(),
              retention);
      if (object.size() != f.byteSize()) throw ApiException.conflict("Sealed copy length mismatch");
      var next =
          new FileReference(
              f.id(),
              f.fileName(),
              f.mimeType(),
              f.byteSize(),
              f.sha256(),
              f.sha512(),
              "SEALED",
              object.bucket(),
              object.key(),
              object.versionId());
      registrations.updateFile(item.versionId(), next);
      sealed.add(next);
    }
    var cert =
        issue(
            "version:" + item.versionId(),
            item.ownerId(),
            r.id(),
            item.versionId(),
            version.versionNumber(),
            r.title(),
            r.referenceNumber() == null
                ? policy.referencePrefix() + "-" + r.id()
                : r.referenceNumber(),
            sealed,
            retention);
    registrations.seal(
        r.id(),
        item.versionId(),
        order,
        item.termYears() == null ? 5 : item.termYears(),
        cert.manifestSha256,
        cert.manifestSha512,
        cert.id(),
        view(cert));
    orders.itemCompleted(order, itemId);
    audit.record(item.ownerId(), "CERTIFICATE_ISSUED", cert.id(), "SUCCESS");
  }

  private CertificateEntity issue(
      String scope,
      String owner,
      String rid,
      String vid,
      int number,
      String title,
      String reference,
      List<FileReference> files,
      Instant retention) {
    var existing = certificates.findByScopeKey(scope);
    if (existing.isPresent() && existing.get().status.equals("VALID")) return existing.get();
    var c = existing.orElseGet(CertificateEntity::new);
    c.scopeKey = scope;
    c.registrationId = rid;
    c.versionId = vid;
    c.versionNumber = number;
    c.ownerId = owner;
    c.referenceNumber = reference;
    c.issuedAt = clock.instant();
    c.code = Hashes.token();
    var manifest = new TreeMap<String, Object>();
    manifest.put("registrationId", rid);
    manifest.put("versionId", vid);
    manifest.put("versionNumber", number);
    manifest.put("ownerId", owner);
    manifest.put("issuedAt", c.issuedAt.toString());
    manifest.put("title", title);
    manifest.put("schemaVersion", 1);
    manifest.put(
        "files",
        files.stream()
            .sorted(Comparator.comparing(FileReference::id))
            .map(
                f -> {
                  var m = new TreeMap<String, Object>();
                  m.put("id", f.id());
                  m.put("fileName", f.fileName());
                  m.put("byteSize", f.byteSize());
                  m.put("mimeType", f.mimeType());
                  m.put("sha256", f.sha256());
                  m.put("sha512", f.sha512());
                  m.put("objectVersion", f.storageVersion());
                  return m;
                })
            .toList());
    c.manifest = json.writeValueAsString(manifest);
    byte[] bytes = c.manifest.getBytes(java.nio.charset.StandardCharsets.UTF_8);
    c.manifestSha256 = Hashes.digest("SHA-256", bytes);
    c.manifestSha512 = Hashes.digest("SHA-512", bytes);
    byte[] timestamp = tsa.timestamp(java.util.HexFormat.of().parseHex(c.manifestSha256));
    var token =
        storage.putLocked(
            "timestamps/" + c.id() + ".tsr", timestamp, "application/timestamp-reply", retention);
    var storedManifest =
        storage.putLocked("manifests/" + c.id() + ".json", bytes, "application/json", retention);
    var pdf =
        signer.sign(
            PdfDocuments.create(
                "Copyrights UK registration certificate",
                List.of(
                    "Reference: " + reference,
                    "Title: " + title,
                    "Version: " + number,
                    "Issued at: " + c.issuedAt,
                    "Certificate: " + c.code,
                    "Manifest SHA-256: " + c.manifestSha256,
                    "Manifest SHA-512: " + c.manifestSha512,
                    "Registration records deposited evidence. It does not determine legal"
                        + " ownership.")));
    var document =
        storage.putLocked("certificates/" + c.id() + ".pdf", pdf, "application/pdf", retention);
    c.bucket = document.bucket();
    c.certificateKey = document.key();
    c.certificateVersion = document.versionId();
    c.timestampKey = token.key();
    c.timestampVersion = token.versionId();
    c.manifestKey = storedManifest.key();
    c.manifestVersion = storedManifest.versionId();
    c.status = "VALID";
    return certificates.save(c);
  }

  private Certificate view(CertificateEntity c) {
    return new Certificate(
        c.code,
        c.versionNumber,
        c.issuedAt,
        c.status,
        "/api/v1/registrations/"
            + c.registrationId
            + "/certificate?versionNumber="
            + c.versionNumber);
  }

  @Override
  public void transferCertificate(String owner, String rid, String transfer) {
    var r = registrations.detail(owner, rid);
    var snap = registrations.snapshot(owner, rid);
    var v = registrations.version(owner, rid, snap.currentVersionId());
    if (!v.status().equals("SEALED"))
      throw ApiException.conflict("Transfer certificate needs a sealed version");
    var retention =
        clock.instant().atZone(ZoneOffset.UTC).plusYears(policy.retentionYears()).toInstant();
    if (r.expiresAt() != null && r.expiresAt().isAfter(retention)) retention = r.expiresAt();
    var cert =
        issue(
            "transfer:" + transfer,
            owner,
            rid,
            v.id(),
            v.versionNumber(),
            r.title(),
            r.referenceNumber(),
            registrations.files(owner, v.id()),
            retention);
    registrations.addCertificate(owner, rid, view(cert));
    audit.record(owner, "TRANSFER_CERTIFICATE_ISSUED", cert.id(), "SUCCESS");
  }

  @Override
  public byte[] certificate(String owner, String rid, Integer version) {
    registrations.snapshot(owner, rid);
    var c =
        (version == null
                ? certificates.findFirstByRegistrationIdAndOwnerIdAndStatusOrderByIssuedAtDesc(
                    rid, owner, "VALID")
                : certificates
                    .findFirstByRegistrationIdAndOwnerIdAndVersionNumberAndStatusOrderByIssuedAtDesc(
                        rid, owner, version, "VALID"))
            .orElseThrow(() -> ApiException.conflict("Certificate is not ready"));
    try (var in = storage.read(c.bucket, c.certificateKey, c.certificateVersion)) {
      byte[] result = in.readNBytes(20971521);
      if (result.length > 20971520) throw ApiException.unavailable();
      return result;
    } catch (java.io.IOException e) {
      throw ApiException.unavailable();
    }
  }

  @Override
  @Transactional(readOnly = true)
  public Verification verify(String code) {
    if (code.length() > 100) throw ApiException.missing();
    var c = certificates.findByCode(code).orElseThrow(ApiException::missing);
    return new Verification(
        c.status.equals("VALID"), c.referenceNumber, null, c.issuedAt, c.manifestSha256, c.status);
  }
}
