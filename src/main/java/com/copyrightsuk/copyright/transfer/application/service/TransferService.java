package com.copyrightsuk.copyright.transfer.application.service;

import com.copyrightsuk.copyright.account.AccountApi;
import com.copyrightsuk.copyright.audit.AuditApi;
import com.copyrightsuk.copyright.registration.RegistrationApi;
import com.copyrightsuk.copyright.registration.api.dto.response.RegistrationResponses;
import com.copyrightsuk.copyright.shared.config.BusinessPolicy;
import com.copyrightsuk.copyright.shared.exception.ApiException;
import com.copyrightsuk.copyright.shared.security.*;
import com.copyrightsuk.copyright.shared.utility.*;
import com.copyrightsuk.copyright.transfer.*;
import com.copyrightsuk.copyright.transfer.api.dto.request.TransferRequests.*;
import com.copyrightsuk.copyright.transfer.api.dto.response.TransferResponses.*;
import com.copyrightsuk.copyright.transfer.infrastructure.persistence.TransferEntity;
import com.copyrightsuk.copyright.transfer.infrastructure.repository.TransferRepository;
import com.copyrightsuk.copyright.upload.UploadApi;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
@Transactional
public class TransferService implements TransferApi {
  private final TransferRepository repository;
  private final RegistrationApi registrations;
  private final UploadApi uploads;
  private final AccountApi accounts;
  private final AuditApi audit;
  private final BusinessPolicy policy;
  private final Clock clock;
  private final DurableJobs jobs;
  private final SecretCipher cipher;
  private final ObjectMapper json;
  private final String invitationBase;

  public TransferService(
      TransferRepository repository,
      RegistrationApi registrations,
      UploadApi uploads,
      AccountApi accounts,
      AuditApi audit,
      BusinessPolicy policy,
      Clock clock,
      DurableJobs jobs,
      SecretCipher cipher,
      ObjectMapper json,
      @Value("${copyright.transfer.invitation-url}") String invitationBase) {
    this.repository = repository;
    this.registrations = registrations;
    this.uploads = uploads;
    this.accounts = accounts;
    this.audit = audit;
    this.policy = policy;
    this.clock = clock;
    this.jobs = jobs;
    this.cipher = cipher;
    this.json = json;
    this.invitationBase = invitationBase;
  }

  private TransferEntity get(String id) {
    return repository.lock(id).orElseThrow(ApiException::missing);
  }

  private void initiator(Actor a, TransferEntity t) {
    a.verified();
    if (!a.id().equals(t.initiatorId)) throw ApiException.missing();
  }

  private void participant(Actor a, TransferEntity t) {
    a.verified();
    if (!a.id().equals(t.initiatorId) && !t.toEmail.equalsIgnoreCase(a.email()))
      throw ApiException.missing();
  }

  private Summary map(TransferEntity t) {
    return new Summary(
        t.id(),
        t.registrationId,
        t.transferType,
        t.status,
        t.toName,
        t.toEmail,
        t.createdAt(),
        t.completedAt);
  }

  private RegistrationResponses.Transfer history(TransferEntity t) {
    return new RegistrationResponses.Transfer(
        t.id(),
        t.registrationId,
        t.transferType,
        t.status,
        t.toName,
        t.toEmail,
        t.createdAt(),
        t.completedAt);
  }

  @Override
  public Created create(Actor a, String rid, Create r) {
    a.verified();
    if (r.toEmail().equalsIgnoreCase(a.email()))
      throw ApiException.invalid("Recipient must be a different identity");
    if (r.toAddress() != null) r.toAddress().validate(policy.postalPatterns());
    var t = new TransferEntity();
    t.registrationId = rid;
    t.initiatorId = a.id();
    t.transferType = r.transferType().name();
    t.toName = r.toName();
    t.toEmail = r.toEmail().toLowerCase(Locale.ROOT);
    t.reason = r.reason();
    t.toOrganization = r.toOrganization();
    t.toAddress = r.toAddress();
    if (r.transferType() == TransferType.INHERITANCE) {
      a.stepUp(clock, Duration.ofMinutes(10));
      if (r.supportingDocumentUploadId() == null)
        throw ApiException.invalid("Inheritance requires clean supporting evidence");
      uploads.evidence(a.id(), r.supportingDocumentUploadId(), rid);
      t.evidenceUploadId = r.supportingDocumentUploadId();
      t.status = "PENDING_ADMIN_REVIEW";
    } else {
      if (r.supportingDocumentUploadId() != null)
        throw ApiException.invalid("Evidence is only supported for inheritance transfers");
      t.status = "PENDING_PAYMENT";
    }
    registrations.beginTransfer(a.id(), rid, t.id());
    repository.save(t);
    registrations.recordTransfer(rid, history(t));
    audit.record(a.id(), "TRANSFER_CREATED", t.id(), "SUCCESS");
    return new Created(
        t.id(),
        t.status,
        r.transferType() == TransferType.STANDARD
            ? policy.price("STANDARD_TRANSFER")
            : policy.price("INHERITANCE_TRANSFER"));
  }

  private void invitation(TransferEntity t) {
    String token = Hashes.token();
    t.invitationHash = Hashes.sha256(token);
    t.invitationExpiresAt = clock.instant().plus(policy.invitationValidity());
    t.lastInvitationAt = clock.instant();
    t.status = "PENDING_ACCEPTANCE";
    String content =
        json.writeValueAsString(
            Map.of(
                "to",
                t.toEmail,
                "subject",
                "Copyright ownership transfer invitation",
                "text",
                "A copyright ownership transfer awaits your review. Sign in with this verified"
                    + " email and complete multi-factor authentication. Transfer: "
                    + t.id()
                    + "\n"
                    + invitationBase
                    + "?transferId="
                    + t.id()
                    + "&token="
                    + token));
    jobs.enqueue(
        "SEND_EMAIL",
        "transfer-invite:" + t.id() + ":" + t.invitationHash,
        Map.of("encrypted", cipher.encrypt(content)));
    registrations.recordTransfer(t.registrationId, history(t));
  }

  @Override
  public Accepted accept(Actor a, String id, Accept r) {
    a.verified();
    a.stepUp(clock, Duration.ofMinutes(10));
    var t = get(id);
    if (!t.toEmail.equalsIgnoreCase(a.email()) || a.id().equals(t.initiatorId))
      throw ApiException.missing();
    if (!t.status.equals("PENDING_ACCEPTANCE")
        || t.transferType.equals("STANDARD") && !t.paid
        || t.transferType.equals("INHERITANCE") && t.reviewerId == null)
      throw ApiException.conflict("Transfer is not ready for acceptance");
    if (t.invitationExpiresAt == null || !t.invitationExpiresAt.isAfter(clock.instant()))
      throw new ApiException(410, "INVITATION_EXPIRED", "Request a new invitation");
    if (!Boolean.TRUE.equals(r.declarationAccepted())
        || r.acceptanceToken() == null
        || !java.security.MessageDigest.isEqual(
            t.invitationHash.getBytes(java.nio.charset.StandardCharsets.US_ASCII),
            Hashes.sha256(r.acceptanceToken())
                .getBytes(java.nio.charset.StandardCharsets.US_ASCII)))
      throw new ApiException(
          403, "INVALID_INVITATION", "Valid invitation and declaration are required");
    accounts.profile(a);
    t.status = "COMPLETED";
    t.completedAt = clock.instant();
    t.invitationHash = null;
    registrations.changeOwner(t.registrationId, t.id(), t.initiatorId, a.id(), history(t));
    jobs.enqueue(
        "TRANSFER_CERTIFICATE",
        "transfer-cert:" + id,
        Map.of("registrationId", t.registrationId, "ownerId", a.id(), "transferId", id));
    audit.record(a.id(), "TRANSFER_ACCEPTED", id, "SUCCESS");
    return new Accepted(id, t.status, t.registrationId);
  }

  @Override
  public Result cancel(Actor a, String id, Cancel r) {
    var t = get(id);
    initiator(a, t);
    if (Set.of("COMPLETED", "CANCELLED", "REJECTED", "EXPIRED").contains(t.status))
      throw ApiException.conflict("Transfer cannot be cancelled");
    if (!t.paid && t.orderId != null) throw ApiException.conflict("Cancel the pending order first");
    if (t.paid) {
      if (policy.refundPolicy().equals("REJECT_PAID_CANCELLATION"))
        throw ApiException.conflict("Paid transfer cancellation requires configured refund review");
      jobs.enqueue(
          "REFUND_TRANSFER",
          "transfer-refund:" + id,
          Map.of("orderId", t.orderId, "transferId", id));
    }
    t.status = "CANCELLED";
    t.invitationHash = null;
    registrations.cancelTransfer(t.registrationId, id);
    registrations.recordTransfer(t.registrationId, history(t));
    audit.record(a.id(), "TRANSFER_CANCELLED", id, "SUCCESS");
    return new Result(id, t.status);
  }

  @Override
  public Summary detail(Actor a, String id) {
    var t = get(id);
    participant(a, t);
    return map(t);
  }

  @Override
  @Transactional(readOnly = true)
  public PageResponse<Summary> list(Actor a, String status, int page, int size, boolean admin) {
    if (admin) a.role("COMPLIANCE_ADMIN");
    else a.verified();
    if (status != null
        && !Set.of(
                "PENDING_PAYMENT",
                "PENDING_ADMIN_REVIEW",
                "APPROVED",
                "REJECTED",
                "PENDING_ACCEPTANCE",
                "COMPLETED",
                "CANCELLED",
                "EXPIRED")
            .contains(status))
      throw new ApiException(400, "INVALID_STATUS", "Unknown transfer status");
    return PageResponse.from(
        repository.findAll(
            (root, q, cb) -> {
              var p = new ArrayList<jakarta.persistence.criteria.Predicate>();
              if (!admin)
                p.add(
                    cb.or(
                        cb.equal(root.get("initiatorId"), a.id()),
                        cb.equal(root.get("toEmail"), a.email().toLowerCase(Locale.ROOT))));
              if (status != null) p.add(cb.equal(root.get("status"), status));
              return cb.and(p.toArray(jakarta.persistence.criteria.Predicate[]::new));
            },
            PageResponse.pageable(page, size, "createdAt,desc", Set.of("createdAt"))),
        this::map);
  }

  @Override
  public Result verify(Actor a, String id, Verify r) {
    a.role("COMPLIANCE_ADMIN");
    a.stepUp(clock, Duration.ofMinutes(10));
    var t = get(id);
    if (a.id().equals(t.initiatorId) || t.toEmail.equalsIgnoreCase(a.email()))
      throw ApiException.forbidden();
    if (!t.status.equals("PENDING_ADMIN_REVIEW"))
      throw ApiException.conflict("Transfer is not awaiting review");
    uploads.evidence(t.initiatorId, t.evidenceUploadId, t.registrationId);
    t.reviewerId = a.id();
    t.complianceNotes = r.complianceNotes();
    if (r.decision() == Decision.APPROVED) {
      invitation(t);
    } else {
      t.status = "REJECTED";
      registrations.cancelTransfer(t.registrationId, id);
      registrations.recordTransfer(t.registrationId, history(t));
    }
    audit.record(a.id(), "TRANSFER_REVIEWED", id, r.decision().name());
    return new Result(id, t.status);
  }

  @Override
  public void resend(Actor a, String id) {
    var t = get(id);
    initiator(a, t);
    if (!t.status.equals("PENDING_ACCEPTANCE"))
      throw ApiException.conflict("No invitation is pending");
    if (t.lastInvitationAt != null && t.lastInvitationAt.plusSeconds(60).isAfter(clock.instant()))
      throw new ApiException(429, "RATE_LIMITED", "Wait before requesting another invitation");
    invitation(t);
    audit.record(a.id(), "TRANSFER_INVITATION_RESENT", id, "SUCCESS");
  }

  @Override
  public UploadApi.EvidenceFile evidence(Actor a, String id, String file) {
    a.role("COMPLIANCE_ADMIN");
    a.stepUp(clock, Duration.ofMinutes(10));
    var t = get(id);
    if (!file.equals(t.evidenceUploadId)) throw ApiException.missing();
    var f = uploads.evidence(t.initiatorId, file, t.registrationId);
    audit.record(a.id(), "TRANSFER_EVIDENCE_READ", id, "SUCCESS");
    return f;
  }

  @Override
  public void reserveOrder(String owner, String id, String order) {
    var t = get(id);
    if (!t.initiatorId.equals(owner)) throw ApiException.missing();
    if (!t.status.equals("PENDING_PAYMENT") || t.orderId != null && !t.orderId.equals(order))
      throw ApiException.conflict("Transfer is not available for payment");
    t.orderId = order;
  }

  @Override
  public void paid(String id, String order) {
    var t = get(id);
    if (!order.equals(t.orderId)) throw ApiException.conflict("Transfer order mismatch");
    if (t.paid) return;
    if (!t.status.equals("PENDING_PAYMENT"))
      throw ApiException.conflict("Transfer was cancelled before settlement");
    t.paid = true;
    invitation(t);
  }

  @Override
  public void unpaidCancelled(String id, String order) {
    var t = get(id);
    if (order.equals(t.orderId) && !t.paid) t.orderId = null;
  }
}
