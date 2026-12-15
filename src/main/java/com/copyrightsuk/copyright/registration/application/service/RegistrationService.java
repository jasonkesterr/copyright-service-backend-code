package com.copyrightsuk.copyright.registration.application.service;

import com.copyrightsuk.copyright.audit.AuditApi;
import com.copyrightsuk.copyright.registration.*;
import com.copyrightsuk.copyright.registration.api.dto.request.RegistrationRequests.*;
import com.copyrightsuk.copyright.registration.api.dto.response.RegistrationResponses.*;
import com.copyrightsuk.copyright.registration.api.dto.response.RegistrationResponses.Renewal;
import com.copyrightsuk.copyright.registration.infrastructure.mapper.RegistrationMapper;
import com.copyrightsuk.copyright.registration.infrastructure.persistence.*;
import com.copyrightsuk.copyright.registration.infrastructure.repository.*;
import com.copyrightsuk.copyright.shared.config.BusinessPolicy;
import com.copyrightsuk.copyright.shared.exception.ApiException;
import com.copyrightsuk.copyright.shared.utility.PageResponse;
import com.copyrightsuk.copyright.shared.validation.Author;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class RegistrationService implements RegistrationApi {
  private final RegistrationRepository registrations;
  private final VersionRepository versions;
  private final AuditApi audit;
  private final BusinessPolicy policy;
  private final Clock clock;
  private final org.springframework.context.ApplicationEventPublisher events;

  public RegistrationService(
      org.springframework.context.ApplicationEventPublisher events,
      RegistrationRepository registrations,
      VersionRepository versions,
      AuditApi audit,
      BusinessPolicy policy,
      Clock clock) {
    this.events = events;
    this.registrations = registrations;
    this.versions = versions;
    this.audit = audit;
    this.policy = policy;
    this.clock = clock;
  }

  @org.springframework.scheduling.annotation.Scheduled(fixedDelay = 60000)
  public void expire() {
    registrations.expire(clock.instant());
  }

  private RegistrationEntity locked(String id) {
    return registrations.lock(id).orElseThrow(ApiException::missing);
  }

  private RegistrationEntity owned(String owner, String id) {
    var r = locked(id);
    if (!r.ownerId.equals(owner)) throw ApiException.missing();
    return r;
  }

  private void editable(RegistrationEntity r, VersionEntity v) {
    if (r.frozenBy != null || r.transferId != null || !v.status.equals("DRAFT"))
      throw ApiException.conflict("Version is frozen or no longer a draft");
  }

  private VersionEntity versionEntity(String id) {
    return versions.findById(id).orElseThrow(ApiException::missing);
  }

  private void authors(List<Author> values) {
    long primary = values.stream().filter(Author::isPrimaryClaimant).count();
    if (primary < 1 || primary > policy.maxPrimaryClaimants())
      throw ApiException.invalid("Claimant count violates configured policy");
    for (var author : values)
      if (!Set.of(Locale.getISOCountries()).contains(author.country()))
        throw ApiException.invalid("Invalid author country");
  }

  private Instant plusYears(Instant at, int years) {
    return at.atZone(ZoneOffset.UTC).plusYears(years).toInstant();
  }

  private void term(int years) {
    if (years != 5 && years != 10) throw ApiException.invalid("Term must be 5 or 10 years");
  }

  @Override
  public Created create(String owner, Create input) {
    authors(input.authors());
    var r = new RegistrationEntity();
    r.ownerId = owner;
    r.title = input.title().strip();
    r.category = input.category();
    r.description = input.description();
    r.creationDate = input.creationDate();
    r.authors = new ArrayList<>(input.authors());
    registrations.save(r);
    var v = new VersionEntity();
    v.registrationId = r.id();
    v.versionNumber = 1;
    versions.save(v);
    audit.record(owner, "REGISTRATION_CREATED", r.id(), "SUCCESS");
    return new Created(r.id(), v.id(), "DRAFT");
  }

  @Override
  public Detail detail(String owner, String id) {
    var r = owned(owner, id);
    return RegistrationMapper.detail(r, versions.findByRegistrationIdOrderByVersionNumber(id));
  }

  @Override
  @Transactional(readOnly = true)
  public PageResponse<Summary> list(
      String owner, String status, String category, String q, int page, int size, String sort) {
    if (status != null
        && !Set.of(
                "DRAFT",
                "PENDING_PAYMENT",
                "PROCESSING",
                "ACTIVE",
                "EXPIRING_SOON",
                "EXPIRED",
                "TRANSFER_PENDING",
                "QUARANTINED",
                "CANCELLED",
                "ARCHIVED_PURGED",
                "TRANSFERRED")
            .contains(status))
      throw new ApiException(400, "INVALID_STATUS", "Unknown registration status");
    Category cat;
    try {
      cat = category == null ? null : Category.valueOf(category);
    } catch (IllegalArgumentException e) {
      throw new ApiException(400, "INVALID_CATEGORY", "Unknown category");
    }
    if (q != null && q.length() > 500)
      throw new ApiException(400, "INVALID_QUERY", "Search too long");
    return PageResponse.from(
        registrations.findAll(
            (root, query, cb) -> {
              var p = new ArrayList<jakarta.persistence.criteria.Predicate>();
              var current = cb.equal(root.get("ownerId"), owner);
              var former =
                  cb.and(
                      cb.not(current),
                      cb.isTrue(
                          cb.function(
                              "jsonb_exists",
                              Boolean.class,
                              root.get("formerOwners"),
                              cb.literal(owner))));
              if (status == null) p.add(cb.or(current, former));
              else if (status.equals("TRANSFERRED")) p.add(former);
              else p.add(cb.and(current, cb.equal(root.get("status"), status)));
              if (cat != null) p.add(cb.equal(root.get("category"), cat));
              if (q != null)
                p.add(
                    cb.like(
                        cb.lower(root.get("title")),
                        "%"
                            + q.toLowerCase(Locale.ROOT)
                                .replace("!", "!!")
                                .replace("%", "!%")
                                .replace("_", "!_")
                            + "%",
                        '!'));
              return cb.and(p.toArray(jakarta.persistence.criteria.Predicate[]::new));
            },
            PageResponse.pageable(page, size, sort, Set.of("createdAt", "title", "expiresAt"))),
        r -> RegistrationMapper.summary(r, r.ownerId.equals(owner) ? r.status : "TRANSFERRED"));
  }

  @Override
  public Detail edit(String owner, String id, String etag, Edit input) {
    var r = owned(owner, id);
    r.match(etag);
    if (!r.status.equals("DRAFT") || r.frozenBy != null)
      throw ApiException.conflict("Only unfrozen draft metadata can be edited");
    if (input.title() != null) {
      if (input.title().isBlank()) throw ApiException.invalid("Title is required");
      r.title = input.title().strip();
    }
    if (input.category() != null) r.category = input.category();
    if (input.description() != null) r.description = input.description();
    if (input.creationDate() != null) r.creationDate = input.creationDate();
    if (input.authors() != null) {
      authors(input.authors());
      r.authors = new ArrayList<>(input.authors());
    }
    registrations.flush();
    audit.record(owner, "REGISTRATION_EDITED", id, "SUCCESS");
    return detail(owner, id);
  }

  @Override
  public void cancel(String owner, String id, String etag) {
    var r = owned(owner, id);
    r.match(etag);
    if (!r.status.equals("DRAFT") || r.frozenBy != null)
      throw ApiException.conflict("Only unfrozen drafts can be cancelled");
    r.status = "CANCELLED";
    versions.findByRegistrationIdOrderByVersionNumber(id).forEach(v -> v.status = "CANCELLED");
    events.publishEvent(new Withdrawn(id, null));
    audit.record(owner, "DRAFT_CANCELLED", id, "SUCCESS");
  }

  @Override
  public Updated update(String owner, String id, Update input) {
    var r = owned(owner, id);
    if (!r.status.equals("ACTIVE") || r.frozenBy != null || r.transferId != null)
      throw ApiException.conflict("Only active registrations may be updated");
    var all = versions.findByRegistrationIdOrderByVersionNumber(id);
    if (all.stream().anyMatch(v -> v.status.equals("DRAFT") || v.status.equals("PROCESSING")))
      throw ApiException.conflict("An update is already pending");
    var v = new VersionEntity();
    v.registrationId = id;
    v.versionNumber = all.stream().mapToInt(a -> a.versionNumber).max().orElse(0) + 1;
    v.revisionNotes = input.revisionNotes();
    if (input.carryForwardPreviousFiles()) {
      var old =
          all.stream()
              .filter(a -> a.status.equals("SEALED"))
              .max(Comparator.comparingInt(a -> a.versionNumber))
              .orElseThrow(() -> ApiException.conflict("No sealed version to carry forward"));
      v.files = new ArrayList<>(old.files);
    }
    versions.save(v);
    audit.record(owner, "UPDATE_CREATED", v.id(), "SUCCESS");
    return new Updated(v.id(), v.versionNumber, "DRAFT");
  }

  @Override
  public Renewal renewal(String owner, String id, int years) {
    term(years);
    var r = owned(owner, id);
    if (!Set.of("ACTIVE", "EXPIRING_SOON", "EXPIRED").contains(r.status)
        || r.transferId != null
        || r.frozenBy != null
        || r.expiresAt == null) throw ApiException.conflict("Registration cannot be renewed");
    return new Renewal(
        id,
        r.expiresAt,
        plusYears(r.expiresAt.isAfter(clock.instant()) ? r.expiresAt : clock.instant(), years),
        policy.price("RENEWAL_" + years),
        "GBP");
  }

  @Override
  public Version version(String owner, String rid, String vid) {
    owned(owner, rid);
    var v = versionEntity(vid);
    if (!v.registrationId.equals(rid)) throw ApiException.missing();
    return RegistrationMapper.version(v);
  }

  @Override
  public Target target(String owner, String vid, boolean mustEdit) {
    var v = versionEntity(vid);
    var r = owned(owner, v.registrationId);
    if (mustEdit) editable(r, v);
    return new Target(r.id(), v.id(), owner, v.status, v.etag());
  }

  @Override
  public void attach(String owner, String vid, FileReference f) {
    var v = versionEntity(vid);
    var r = owned(owner, v.registrationId);
    editable(r, v);
    if (v.files.stream().noneMatch(a -> a.id().equals(f.id()))) v.files.add(f);
  }

  @Override
  public void updateFile(String vid, FileReference f) {
    var v = versionEntity(vid);
    locked(v.registrationId);
    if (v.status.equals("SEALED")) throw ApiException.conflict("Sealed files are immutable");
    for (int i = 0; i < v.files.size(); i++)
      if (v.files.get(i).id().equals(f.id())) {
        v.files.set(i, f);
        return;
      }
    throw ApiException.missing();
  }

  @Override
  public void removeFile(String owner, String rid, String vid, String fid, String etag) {
    var r = owned(owner, rid);
    var v = versionEntity(vid);
    if (!v.registrationId.equals(rid)) throw ApiException.missing();
    v.match(etag);
    editable(r, v);
    if (!v.files.removeIf(f -> f.id().equals(fid))) throw ApiException.missing();
    events.publishEvent(new Withdrawn(rid, fid));
    audit.record(owner, "DRAFT_FILE_REMOVED", fid, "SUCCESS");
  }

  @Override
  public List<FileReference> files(String owner, String vid) {
    target(owner, vid, false);
    return List.copyOf(versionEntity(vid).files);
  }

  @Override
  public Snapshot snapshot(String owner, String id) {
    var r = owned(owner, id);
    String vid =
        versions
            .findByRegistrationIdAndVersionNumber(id, r.currentVersionNumber)
            .orElseThrow(ApiException::missing)
            .id();
    return new Snapshot(id, owner, r.title, r.status, vid, r.expiresAt, r.transferId, r.frozenBy);
  }

  @Override
  public void freeze(String owner, String rid, String vid, String order) {
    var r = owned(owner, rid);
    if (r.frozenBy != null && !r.frozenBy.equals(order))
      throw ApiException.conflict("Registration is already in checkout");
    if (r.transferId != null) throw ApiException.conflict("Transfer pending");
    if (vid != null) {
      var v = versionEntity(vid);
      if (!v.registrationId.equals(rid)) throw ApiException.missing();
      editable(r, v);
      if (v.files.isEmpty()
          || v.files.stream().anyMatch(f -> !Set.of("CLEAN", "SEALED").contains(f.status())))
        throw ApiException.conflict("All files must pass verification before checkout");
    }
    r.frozenBy = order;
    if (r.status.equals("DRAFT")) r.status = "PENDING_PAYMENT";
  }

  @Override
  public void unfreeze(String id, String order) {
    var r = locked(id);
    if (order.equals(r.frozenBy)) {
      r.frozenBy = null;
      if (r.status.equals("PENDING_PAYMENT")) r.status = "DRAFT";
    }
  }

  @Override
  public void beginProcessing(String rid, String vid, String order) {
    var r = locked(rid);
    var v = versionEntity(vid);
    if (!v.registrationId.equals(rid) || !order.equals(r.frozenBy))
      throw ApiException.conflict("Order does not own the frozen version");
    if (v.status.equals("SEALED")) return;
    if (!Set.of("DRAFT", "PROCESSING").contains(v.status))
      throw ApiException.conflict("Version cannot be processed");
    v.status = "PROCESSING";
    if (r.originalRegisteredAt == null) r.status = "PROCESSING";
  }

  @Override
  public void seal(
      String rid,
      String vid,
      String order,
      int years,
      String h256,
      String h512,
      String timestamp,
      Certificate cert) {
    var r = locked(rid);
    var v = versionEntity(vid);
    if (!v.registrationId.equals(rid)) throw ApiException.missing();
    if (v.status.equals("SEALED")) return;
    if (!v.status.equals("PROCESSING")
        || !order.equals(r.frozenBy)
        || v.files.stream().anyMatch(f -> !f.status().equals("SEALED")))
      throw ApiException.conflict("Evidence is not ready to seal");
    v.status = "SEALED";
    v.manifestSha256 = h256;
    v.manifestSha512 = h512;
    v.timestampTokenRef = timestamp;
    v.depositedAt = clock.instant();
    if (r.originalRegisteredAt == null) {
      term(years);
      r.originalRegisteredAt = v.depositedAt;
      r.expiresAt = plusYears(v.depositedAt, years);
      r.referenceNumber = policy.referencePrefix() + "-" + r.id();
    }
    r.currentVersionNumber = v.versionNumber;
    r.status = "ACTIVE";
    r.certificates.add(cert);
    r.frozenBy = null;
    audit.record(r.ownerId, "VERSION_SEALED", vid, "SUCCESS");
  }

  @Override
  public void quarantine(String rid, String vid) {
    var r = locked(rid);
    var v = versionEntity(vid);
    if (!v.registrationId.equals(rid) || v.status.equals("SEALED"))
      throw ApiException.conflict("Sealed evidence cannot be changed");
    v.status = "QUARANTINED";
    if (r.originalRegisteredAt == null) r.status = "QUARANTINED";
    audit.record(r.ownerId, "VERSION_QUARANTINED", vid, "FAILURE");
  }

  @Override
  public void extend(String id, String item, int years) {
    term(years);
    var r = locked(id);
    if (r.appliedRenewals.contains(item)) return;
    if (r.expiresAt == null || r.transferId != null)
      throw ApiException.conflict("Renewal cannot settle");
    r.expiresAt =
        plusYears(r.expiresAt.isAfter(clock.instant()) ? r.expiresAt : clock.instant(), years);
    events.publishEvent(
        new Renewed(
            id,
            r.expiresAt,
            versions.findByRegistrationIdOrderByVersionNumber(id).stream()
                .filter(v -> v.status.equals("SEALED"))
                .flatMap(v -> v.files.stream())
                .toList()));
    r.appliedRenewals.add(item);
    r.status = "ACTIVE";
    r.frozenBy = null;
  }

  @Override
  public void beginTransfer(String owner, String rid, String tid) {
    var r = owned(owner, rid);
    if (!Set.of("ACTIVE", "EXPIRING_SOON", "EXPIRED").contains(r.status)
        || r.frozenBy != null
        || r.transferId != null
        || versions.findByRegistrationIdOrderByVersionNumber(rid).stream()
            .anyMatch(v -> Set.of("DRAFT", "PROCESSING").contains(v.status)))
      throw ApiException.conflict("Conflicting registration operation");
    r.priorStatus = r.status;
    r.status = "TRANSFER_PENDING";
    r.transferId = tid;
  }

  @Override
  public void cancelTransfer(String id, String tid) {
    var r = locked(id);
    if (tid.equals(r.transferId)) {
      r.transferId = null;
      r.status = r.priorStatus;
      r.priorStatus = null;
    }
  }

  @Override
  public void changeOwner(String id, String tid, String old, String next, Transfer history) {
    var r = owned(old, id);
    if (!tid.equals(r.transferId)) throw ApiException.conflict("Transfer lock is missing");
    r.formerOwners.add(old);
    r.ownerId = next;
    r.transferId = null;
    r.status = r.priorStatus;
    r.priorStatus = null;
    r.transferHistory.removeIf(t -> t.transferId().equals(tid));
    r.transferHistory.add(history);
    audit.record(next, "OWNERSHIP_CHANGED", id, "SUCCESS");
  }

  @Override
  public void recordTransfer(String id, Transfer t) {
    var r = locked(id);
    r.transferHistory.removeIf(v -> v.transferId().equals(t.transferId()));
    r.transferHistory.add(t);
  }

  @Override
  public void addCertificate(String owner, String id, Certificate certificate) {
    var r = owned(owner, id);
    if (r.certificates.stream()
        .noneMatch(c -> c.certificateCode().equals(certificate.certificateCode())))
      r.certificates.add(certificate);
  }
}
