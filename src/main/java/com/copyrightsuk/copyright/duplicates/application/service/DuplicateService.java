package com.copyrightsuk.copyright.duplicates.application.service;

import com.copyrightsuk.copyright.audit.AuditApi;
import com.copyrightsuk.copyright.duplicates.infrastructure.persistence.*;
import com.copyrightsuk.copyright.duplicates.infrastructure.repository.*;
import com.copyrightsuk.copyright.orders.*;
import com.copyrightsuk.copyright.orders.api.dto.response.OrderResponses.Grant;
import com.copyrightsuk.copyright.registration.RegistrationApi;
import com.copyrightsuk.copyright.shared.config.BusinessPolicy;
import com.copyrightsuk.copyright.shared.exception.ApiException;
import com.copyrightsuk.copyright.shared.security.Actor;
import com.copyrightsuk.copyright.upload.StorageApi;
import java.time.*;
import java.util.*;
import java.util.zip.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

@org.springframework.stereotype.Service
@Transactional
public class DuplicateService implements GrantReader {
  private final GrantRepository grants;
  private final ClaimRepository claims;
  private final RegistrationApi registrations;
  private final StorageApi storage;
  private final OrdersApi orders;
  private final BusinessPolicy policy;
  private final Clock clock;
  private final AuditApi audit;

  public DuplicateService(
      GrantRepository grants,
      ClaimRepository claims,
      RegistrationApi registrations,
      StorageApi storage,
      OrdersApi orders,
      BusinessPolicy policy,
      Clock clock,
      AuditApi audit) {
    this.grants = grants;
    this.claims = claims;
    this.registrations = registrations;
    this.storage = storage;
    this.orders = orders;
    this.policy = policy;
    this.clock = clock;
    this.audit = audit;
  }

  public void issue(String order, String item) {
    var line =
        orders.processing(order).stream()
            .filter(i -> i.id().equals(item) && i.type().equals("DUPLICATE_WORK_DIGITAL"))
            .findFirst()
            .orElseThrow(ApiException::missing);
    if (grants.existsByItemId(item)) return;
    if (!line.status().equals("PROCESSING")
        || !registrations
            .version(line.ownerId(), line.registrationId(), line.versionId())
            .status()
            .equals("SEALED")) throw ApiException.conflict("No sealed deposit for this order");
    var g = new GrantEntity();
    g.orderId = order;
    g.itemId = item;
    g.registrationId = line.registrationId();
    g.versionId = line.versionId();
    g.ownerId = line.ownerId();
    g.expiresAt = clock.instant().plus(policy.downloadValidity());
    g.maxDownloads = policy.maxDownloads();
    grants.save(g);
    orders.itemCompleted(order, item);
    audit.record(g.ownerId, "GRANT_ISSUED", g.id(), "SUCCESS");
  }

  public List<Grant> forOrder(String owner, String order) {
    var result = new ArrayList<Grant>();
    for (var g : grants.findByOrderIdAndOwnerId(order, owner)) {
      try {
        registrations.snapshot(owner, g.registrationId);
      } catch (ApiException e) {
        if (e.status() == 404) continue;
        throw e;
      }
      String status =
          !g.expiresAt.isAfter(clock.instant())
              ? "EXPIRED"
              : g.downloadCount >= g.maxDownloads ? "EXHAUSTED" : "READY";
      result.add(
          new Grant(
              g.id(),
              g.registrationId,
              g.versionId,
              status,
              g.expiresAt,
              g.maxDownloads,
              g.downloadCount));
    }
    return result;
  }

  private GrantEntity entitled(Actor a, String rid, String id) {
    a.verified();
    var g = grants.lock(id).orElseThrow(ApiException::missing);
    if (!rid.equals(g.registrationId) || !a.id().equals(g.ownerId)) throw ApiException.missing();
    registrations.snapshot(a.id(), rid);
    if (!g.expiresAt.isAfter(clock.instant()))
      throw new ApiException(410, "GRANT_EXPIRED", "Download grant expired");
    return g;
  }

  public record Claim(String claimId, Instant expiresAt) {}

  public Claim claim(Actor a, String rid, String id) {
    a.stepUp(clock, Duration.ofMinutes(10));
    var g = entitled(a, rid, id);
    if (g.downloadCount >= g.maxDownloads)
      throw new ApiException(429, "DOWNLOAD_LIMIT", "No download claims remain");
    var existing =
        claims.findFirstByGrantIdAndBindingAndConsumedAtIsNullOrderByCreatedAtAsc(id, a.binding());
    if (existing.isPresent()) {
      var c = existing.get();
      if (c.expiresAt.isAfter(clock.instant()))
        throw ApiException.conflict("Use the active claim before requesting another");
      c.consumedAt = clock.instant();
    }
    var c = new ClaimEntity();
    c.binding = a.binding();
    c.grantId = id;
    c.expiresAt = clock.instant().plus(policy.claimValidity());
    if (c.expiresAt.isAfter(g.expiresAt)) c.expiresAt = g.expiresAt;
    g.downloadCount++;
    claims.save(c);
    audit.record(a.id(), "DUPLICATE_CLAIM", id, "SUCCESS");
    return new Claim(c.id(), c.expiresAt);
  }

  public StreamingResponseBody download(Actor a, String rid, String id) {
    var g = entitled(a, rid, id);
    var claim =
        claims
            .findFirstByGrantIdAndBindingAndConsumedAtIsNullOrderByCreatedAtAsc(id, a.binding())
            .orElseThrow(() -> ApiException.conflict("Claim a download first"));
    if (!claim.expiresAt.isAfter(clock.instant()))
      throw new ApiException(410, "CLAIM_EXPIRED", "Claim has expired");
    var files = registrations.files(a.id(), g.versionId);
    if (files.isEmpty() || files.stream().anyMatch(f -> !"SEALED".equals(f.status())))
      throw ApiException.conflict("Archive is not ready");
    claim.consumedAt = clock.instant();
    audit.record(a.id(), "DUPLICATE_DOWNLOAD", id, "STARTED");
    return output -> {
      var zip = new ZipOutputStream(output);
      int n = 0;
      for (var file : files) {
        zip.putNextEntry(
            new ZipEntry(++n + "-" + file.fileName().replaceAll("[^A-Za-z0-9._ -]", "_")));
        try (var in = storage.read(file.bucket(), file.key(), file.storageVersion())) {
          if (in.transferTo(zip) != file.byteSize())
            throw new java.io.IOException("Incomplete deposit");
        }
        zip.closeEntry();
      }
      zip.finish();
      zip.flush();
    };
  }
}
