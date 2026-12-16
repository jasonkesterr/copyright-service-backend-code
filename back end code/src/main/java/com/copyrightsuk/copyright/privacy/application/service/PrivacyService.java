package com.copyrightsuk.copyright.privacy.application.service;

import com.copyrightsuk.copyright.account.AccountApi;
import com.copyrightsuk.copyright.audit.AuditApi;
import com.copyrightsuk.copyright.privacy.infrastructure.persistence.PrivacyRequestEntity;
import com.copyrightsuk.copyright.privacy.infrastructure.repository.PrivacyRepository;
import com.copyrightsuk.copyright.shared.exception.ApiException;
import com.copyrightsuk.copyright.shared.security.*;
import com.copyrightsuk.copyright.shared.utility.DurableJobs;
import com.copyrightsuk.copyright.upload.StorageApi;
import java.time.*;
import java.util.*;
import tools.jackson.databind.ObjectMapper;

@org.springframework.stereotype.Service
@org.springframework.transaction.annotation.Transactional
public class PrivacyService {
  private final PrivacyRepository repository;
  private final StorageApi storage;
  private final AccountApi accounts;
  private final AuditApi audit;
  private final Clock clock;
  private final SecretCipher cipher;
  private final DurableJobs jobs;
  private final ObjectMapper json;

  public PrivacyService(
      PrivacyRepository repo,
      StorageApi storage,
      AccountApi accounts,
      AuditApi audit,
      Clock clock,
      SecretCipher cipher,
      DurableJobs jobs,
      ObjectMapper json) {
    this.repository = repo;
    this.storage = storage;
    this.accounts = accounts;
    this.audit = audit;
    this.clock = clock;
    this.cipher = cipher;
    this.jobs = jobs;
    this.json = json;
  }

  public record Result(String requestId, String status, String downloadUrl, Instant expiresAt) {}

  public Result request(Actor actor, String kind, String reason) {
    actor.verified();
    actor.stepUp(clock, Duration.ofMinutes(10));
    accounts.profile(actor);
    if (repository.existsByOwnerIdAndKindAndStatus(actor.id(), kind, "QUEUED"))
      throw ApiException.conflict("A request is already queued");
    var r = new PrivacyRequestEntity();
    r.kind = kind;
    r.ownerId = actor.id();
    if (reason != null) r.encryptedReason = cipher.encrypt(reason);
    repository.save(r);
    if (kind.equals("EXPORT"))
      jobs.enqueue("PROFILE_EXPORT", "export:" + r.id(), Map.of("requestId", r.id()));
    audit.record(actor.id(), "PRIVACY_" + kind, r.id(), "QUEUED");
    return new Result(r.id(), r.status, null, null);
  }

  public void export(String id) {
    var r = repository.lock(id).orElseThrow(ApiException::missing);
    if (!r.kind.equals("EXPORT") || !r.status.equals("QUEUED")) return;
    var profile = accounts.internalProfile(r.ownerId);
    var file =
        storage.putTemporary(
            "exports/" + r.id() + ".json", json.writeValueAsBytes(profile), "application/json");
    if (file.versionId() == null) throw ApiException.unavailable();
    r.storageKey = file.key();
    r.storageVersion = file.versionId();
    r.expiresAt = clock.instant().plusSeconds(900);
    r.status = "READY";
    audit.record(r.ownerId, "EXPORT_READY", id, "SUCCESS");
  }

  public Result get(Actor actor, String id) {
    actor.verified();
    var r = repository.findById(id).orElseThrow(ApiException::missing);
    if (!r.kind.equals("EXPORT") || !r.ownerId.equals(actor.id())) throw ApiException.missing();
    if (r.expiresAt != null && !r.expiresAt.isAfter(clock.instant()))
      throw new ApiException(410, "EXPORT_EXPIRED", "Request a new export");
    return new Result(
        id,
        r.status,
        r.status.equals("READY")
            ? storage.signedGet(r.storageKey, r.storageVersion, r.expiresAt)
            : null,
        r.expiresAt);
  }
}
