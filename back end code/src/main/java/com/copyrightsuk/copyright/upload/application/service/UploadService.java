package com.copyrightsuk.copyright.upload.application.service;

import com.copyrightsuk.copyright.audit.AuditApi;
import com.copyrightsuk.copyright.registration.RegistrationApi;
import com.copyrightsuk.copyright.registration.RegistrationApi.FileReference;
import com.copyrightsuk.copyright.shared.config.BusinessPolicy;
import com.copyrightsuk.copyright.shared.exception.ApiException;
import com.copyrightsuk.copyright.upload.*;
import com.copyrightsuk.copyright.upload.api.dto.request.UploadRequests.*;
import com.copyrightsuk.copyright.upload.api.dto.response.UploadResponses.*;
import com.copyrightsuk.copyright.upload.domain.repository.MalwareScanner;
import com.copyrightsuk.copyright.upload.infrastructure.persistence.*;
import com.copyrightsuk.copyright.upload.infrastructure.repository.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class UploadService implements UploadApi {
  private final UploadRepository uploads;
  private final EvidenceDraftRepository drafts;
  private final RegistrationApi registrations;
  private final StorageApi storage;
  private final BusinessPolicy policy;
  private final AuditApi audit;
  private final Clock clock;
  private final JdbcTemplate jdbc;
  private final MalwareScanner scanner;
  private final TransactionTemplate tx;

  public UploadService(
      UploadRepository uploads,
      EvidenceDraftRepository drafts,
      RegistrationApi registrations,
      StorageApi storage,
      BusinessPolicy policy,
      AuditApi audit,
      Clock clock,
      @org.springframework.beans.factory.annotation.Qualifier("uploadJdbc") JdbcTemplate jdbc,
      MalwareScanner scanner,
      PlatformTransactionManager tm) {
    this.uploads = uploads;
    this.drafts = drafts;
    this.registrations = registrations;
    this.storage = storage;
    this.policy = policy;
    this.audit = audit;
    this.clock = clock;
    this.jdbc = jdbc;
    this.scanner = scanner;
    this.tx = new TransactionTemplate(tm);
  }

  private UploadEntity own(String owner, String id) {
    var u = uploads.lock(id).orElseThrow(ApiException::missing);
    if (!u.ownerId.equals(owner)) throw ApiException.missing();
    return u;
  }

  private void active(UploadEntity u) {
    if (!u.expiresAt.isAfter(clock.instant()))
      throw new ApiException(410, "UPLOAD_EXPIRED", "Upload expired");
    if (!u.status.equals("UPLOADING")) throw ApiException.conflict("Upload is no longer active");
    authorize(u, true);
  }

  private void authorize(UploadEntity u, boolean edit) {
    if (u.targetType.equals("REGISTRATION_VERSION"))
      registrations.target(u.ownerId, u.targetId, edit);
    else {
      var d = drafts.findById(u.targetId).orElseThrow(ApiException::missing);
      if (!d.ownerId.equals(u.ownerId) || !d.status.equals("DRAFT")) throw ApiException.missing();
      registrations.snapshot(u.ownerId, d.registrationId);
    }
  }

  private int count(UploadEntity u) {
    return Math.toIntExact((u.byteSize + u.partSizeBytes - 1) / u.partSizeBytes);
  }

  private PartURL signed(UploadEntity u, int part) {
    var s =
        storage.sign(
            u.storageKey,
            u.providerUploadId,
            part,
            clock.instant().plusSeconds(600).isBefore(u.expiresAt)
                ? clock.instant().plusSeconds(600)
                : u.expiresAt);
    return new PartURL(s.partNumber(), s.presignedUrl(), s.expiresAt(), s.requiredHeaders());
  }

  private void release(UploadEntity u) {
    if (!u.reservationReleased) {
      jdbc.update(
          "update upload.upload_quota set reserved_bytes=reserved_bytes-? where owner_id=?",
          u.byteSize,
          u.ownerId);
      u.reservationReleased = true;
    }
  }

  @Override
  @Transactional
  public Initialized init(String owner, Init r) {
    if (r.byteSize() > policy.maxFileBytes())
      throw new ApiException(413, "FILE_TOO_LARGE", "File exceeds configured limit");
    if (!policy.allowedMimeTypes().contains(r.mimeType())
        || r.fileName().contains("/")
        || r.fileName().contains("\\")
        || r.fileName().chars().anyMatch(Character::isISOControl))
      throw ApiException.invalid("Unsupported media type or file name");
    var u = new UploadEntity();
    u.ownerId = owner;
    u.targetType = r.targetType().name();
    u.targetId = r.targetId();
    u.fileName = r.fileName();
    u.mimeType = r.mimeType();
    u.byteSize = r.byteSize();
    u.clientSha256 = r.clientSha256();
    u.partSizeBytes = policy.partSizeBytes();
    u.expiresAt = clock.instant().plus(policy.uploadValidity());
    u.storageKey = "staging/" + u.id();
    authorize(u, true);
    u.registrationId =
        u.targetType.equals("REGISTRATION_VERSION")
            ? registrations.target(owner, u.targetId, true).registrationId()
            : drafts.findById(u.targetId).orElseThrow().registrationId;
    if (count(u) > 10000) throw ApiException.invalid("Too many multipart parts");
    jdbc.update(
        "insert into upload.upload_quota(owner_id,reserved_bytes) values (?,0) on conflict do"
            + " nothing",
        owner);
    int reserved =
        jdbc.update(
            "update upload.upload_quota set reserved_bytes=reserved_bytes+? where owner_id=? and"
                + " reserved_bytes <= ?",
            u.byteSize,
            owner,
            policy.maxAccountStagingBytes() - u.byteSize);
    if (reserved != 1)
      throw new ApiException(413, "QUOTA_EXCEEDED", "Account staging quota exceeded");
    u.providerUploadId = storage.begin(u.storageKey, u.mimeType);
    uploads.save(u);
    var parts = new ArrayList<PartURL>();
    for (int i = 1; i <= count(u); i++) parts.add(signed(u, i));
    audit.record(owner, "UPLOAD_STARTED", u.id(), "SUCCESS");
    return new Initialized(u.id(), u.partSizeBytes, parts);
  }

  @Override
  @Transactional
  public Completed complete(String owner, String id, Complete r) {
    var u = own(owner, id);
    active(u);
    var parts = r.etags().stream().sorted(Comparator.comparingInt(ETag::partNumber)).toList();
    if (parts.size() != count(u))
      throw ApiException.invalid("All parts must be supplied exactly once");
    for (int i = 0; i < parts.size(); i++)
      if (parts.get(i).partNumber() != i + 1) throw ApiException.invalid("Invalid part sequence");
    var listed = storage.parts(u.storageKey, u.providerUploadId);
    if (!new HashSet<>(listed)
        .equals(
            new HashSet<>(
                parts.stream().map(p -> new StorageApi.Part(p.partNumber(), p.etag())).toList())))
      throw ApiException.invalid("Part ETags do not match storage");
    var object = storage.complete(u.storageKey, u.providerUploadId, listed);
    for (var part : parts)
      jdbc.update(
          "insert into upload.upload_part(upload_id,part_number,etag) values (?,?,?)",
          u.id(),
          part.partNumber(),
          part.etag());
    u.storageVersion = object.versionId();
    u.status = object.size() == u.byteSize ? "STAGED" : "QUARANTINED";
    if (u.status.equals("STAGED") && u.targetType.equals("REGISTRATION_VERSION"))
      registrations.attach(owner, u.targetId, reference(u));
    release(u);
    audit.record(owner, "UPLOAD_COMPLETED", u.id(), u.status);
    return new Completed(u.id(), u.status);
  }

  @Override
  @Transactional
  public Snapshot status(String owner, String id) {
    var u = own(owner, id);
    if (!u.expiresAt.isAfter(clock.instant()) && u.status.equals("UPLOADING"))
      throw new ApiException(410, "UPLOAD_EXPIRED", "Upload expired");
    var parts =
        u.status.equals("UPLOADING")
            ? storage.parts(u.storageKey, u.providerUploadId).stream()
                .map(p -> new PartETag(p.partNumber(), p.etag()))
                .toList()
            : List.<PartETag>of();
    return new Snapshot(new Status(id, u.status, parts, u.expiresAt), u.etag());
  }

  @Override
  @Transactional
  public Refreshed refresh(String owner, String id, Refresh r) {
    var u = own(owner, id);
    active(u);
    if (new HashSet<>(r.partNumbers()).size() != r.partNumbers().size()
        || r.partNumbers().stream().anyMatch(p -> p < 1 || p > count(u)))
      throw ApiException.invalid("Invalid part numbers");
    return new Refreshed(r.partNumbers().stream().map(p -> signed(u, p)).toList());
  }

  @Override
  @Transactional
  public void abort(String owner, String id, String etag) {
    var u = own(owner, id);
    u.match(etag);
    active(u);
    storage.abort(u.storageKey, u.providerUploadId);
    u.status = "ABORTED";
    release(u);
    audit.record(owner, "UPLOAD_ABORTED", id, "SUCCESS");
  }

  @Override
  @Transactional
  public EvidenceDraft draft(String owner, String rid) {
    var r = registrations.snapshot(owner, rid);
    if (r.transferId() != null
        || r.frozenBy() != null
        || !Set.of("ACTIVE", "EXPIRING_SOON", "EXPIRED").contains(r.status()))
      throw ApiException.conflict("Registration is not eligible for transfer evidence");
    var d = new EvidenceDraftEntity();
    d.ownerId = owner;
    d.registrationId = rid;
    drafts.save(d);
    return new EvidenceDraft(d.id(), "DRAFT");
  }

  @Override
  @Transactional
  public EvidenceFile evidence(String owner, String uid, String rid) {
    var u = own(owner, uid);
    if (!u.targetType.equals("TRANSFER_EVIDENCE") || !rid.equals(u.registrationId))
      throw ApiException.missing();
    if (!u.status.equals("CLEAN"))
      throw ApiException.conflict("Transfer evidence has not passed screening");
    return evidenceValue(u);
  }

  @Override
  @Transactional(readOnly = true)
  public EvidenceFile evidenceFile(String id) {
    var u = uploads.findById(id).orElseThrow(ApiException::missing);
    if (!u.targetType.equals("TRANSFER_EVIDENCE")) throw ApiException.missing();
    return evidenceValue(u);
  }

  private EvidenceFile evidenceValue(UploadEntity u) {
    return new EvidenceFile(
        u.id(),
        u.ownerId,
        u.registrationId,
        u.fileName,
        u.status,
        storage.stagingBucket(),
        u.storageKey,
        u.storageVersion,
        u.byteSize);
  }

  private FileReference reference(UploadEntity u) {
    return new FileReference(
        u.id(),
        u.fileName,
        u.mimeType,
        u.byteSize,
        u.sha256,
        u.sha512,
        u.status,
        storage.stagingBucket(),
        u.storageKey,
        u.storageVersion);
  }

  @Override
  public List<FileReference> readyFiles(String owner, String vid) {
    var files = registrations.files(owner, vid);
    if (files.isEmpty()
        || files.stream().anyMatch(f -> !Set.of("CLEAN", "SEALED").contains(f.status())))
      throw ApiException.conflict("Files must pass integrity and malware checks");
    return files;
  }

  @Override
  public void verifyStaged() {
    var task =
        tx.execute(
            s -> {
              var u = uploads.nextStaged(clock.instant()).orElse(null);
              if (u != null) u.verificationLease = clock.instant().plusSeconds(600);
              return u;
            });
    if (task == null) return;
    Path temp = null;
    try {
      temp = Files.createTempFile("copyright-scan-", ".deposit");
      var h256 = MessageDigest.getInstance("SHA-256");
      var h512 = MessageDigest.getInstance("SHA-512");
      long size = 0;
      try (var in = storage.read(storage.stagingBucket(), task.storageKey, task.storageVersion);
          var out = Files.newOutputStream(temp)) {
        byte[] b = new byte[65536];
        int n;
        while ((n = in.read(b)) != -1) {
          size += n;
          if (size > task.byteSize) throw ApiException.invalid("Stored length mismatch");
          h256.update(b, 0, n);
          h512.update(b, 0, n);
          out.write(b, 0, n);
        }
      }
      String a = HexFormat.of().formatHex(h256.digest()),
          b = HexFormat.of().formatHex(h512.digest());
      if (size != task.byteSize
          || !MessageDigest.isEqual(
              a.getBytes(java.nio.charset.StandardCharsets.US_ASCII),
              task.clientSha256.getBytes(java.nio.charset.StandardCharsets.US_ASCII)))
        throw ApiException.invalid("File integrity verification failed");
      scanner.check(temp);
      tx.executeWithoutResult(
          s -> {
            var u = uploads.lock(task.id()).orElseThrow();
            if (!u.status.equals("STAGED")) return;
            u.sha256 = a;
            u.sha512 = b;
            u.status = "CLEAN";
            u.verificationLease = null;
            if (u.targetType.equals("REGISTRATION_VERSION"))
              registrations.updateFile(u.targetId, reference(u));
            audit.record(u.ownerId, "FILE_VERIFIED", u.id(), "SUCCESS");
          });
    } catch (ApiException e) {
      if (e.status() == 422)
        tx.executeWithoutResult(
            s -> {
              var u = uploads.lock(task.id()).orElseThrow();
              if (!u.status.equals("STAGED")) return;
              u.status = "QUARANTINED";
              u.verificationLease = null;
              if (u.targetType.equals("REGISTRATION_VERSION")) {
                registrations.updateFile(u.targetId, reference(u));
                registrations.quarantine(u.registrationId, u.targetId);
              }
              audit.record(u.ownerId, "FILE_QUARANTINED", u.id(), "FAILURE");
            });
      else throw e;
    } catch (java.io.IOException | java.security.NoSuchAlgorithmException e) {
      throw ApiException.unavailable();
    } finally {
      if (temp != null)
        try {
          Files.deleteIfExists(temp);
        } catch (java.io.IOException ignored) {
          org.slf4j.LoggerFactory.getLogger(getClass()).warn("Temporary scan file cleanup failed");
        }
    }
  }

  @org.springframework.context.event.EventListener
  @Transactional
  public void withdrawn(RegistrationApi.Withdrawn event) {
    for (var candidate :
        uploads.findByRegistrationIdAndTargetType(event.registrationId(), "REGISTRATION_VERSION")) {
      if (event.fileId() != null && !event.fileId().equals(candidate.id())) continue;
      var u = uploads.lock(candidate.id()).orElseThrow();
      if (u.status.equals("UPLOADING")) {
        storage.abort(u.storageKey, u.providerUploadId);
        release(u);
        u.status = "ABORTED";
      } else if (Set.of("STAGED", "CLEAN").contains(u.status)) u.status = "REMOVED";
    }
  }

  @Override
  @Transactional
  public void reconcileExpired() {
    for (var candidate :
        uploads.findTop50ByStatusAndExpiresAtBefore("UPLOADING", clock.instant())) {
      var u = uploads.lock(candidate.id()).orElseThrow();
      if (!u.status.equals("UPLOADING")) continue;
      storage.abort(u.storageKey, u.providerUploadId);
      u.status = "EXPIRED";
      release(u);
    }
  }
}
