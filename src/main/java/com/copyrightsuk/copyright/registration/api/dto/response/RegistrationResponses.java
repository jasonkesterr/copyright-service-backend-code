package com.copyrightsuk.copyright.registration.api.dto.response;

import com.copyrightsuk.copyright.registration.api.dto.request.RegistrationRequests.Category;
import com.copyrightsuk.copyright.shared.validation.Author;
import java.time.*;
import java.util.List;

public final class RegistrationResponses {
  private RegistrationResponses() {}

  public record Created(String id, String versionId, String status) {}

  public record Updated(String versionId, int versionNumber, String status) {}

  public record Renewal(
      String registrationId,
      Instant currentExpiresAt,
      Instant projectedExpiresAt,
      long feePence,
      String currency) {}

  public record WorkFile(
      String id,
      String fileName,
      String mimeType,
      long byteSize,
      String sha256,
      String sha512,
      String status) {}

  @jakarta.persistence.Embeddable
  public record Certificate(
      String certificateCode, int versionNumber, Instant issuedAt, String status, String url) {}

  @jakarta.persistence.Embeddable
  public record Transfer(
      String transferId,
      String registrationId,
      String transferType,
      String status,
      String toName,
      String toEmail,
      Instant createdAt,
      Instant completedAt) {}

  public record Version(
      String id,
      int versionNumber,
      String status,
      String revisionNotes,
      Instant depositedAt,
      List<WorkFile> files,
      String manifestSha256,
      String manifestSha512,
      String timestampTokenRef) {}

  public record Summary(
      String id,
      String referenceNumber,
      String title,
      Category category,
      String status,
      int currentVersionNumber,
      Instant originalRegisteredAt,
      Instant expiresAt,
      String latestCertificateUrl) {}

  public record Detail(
      String id,
      String referenceNumber,
      String title,
      Category category,
      String status,
      int currentVersionNumber,
      Instant originalRegisteredAt,
      Instant expiresAt,
      String latestCertificateUrl,
      String description,
      LocalDate creationDate,
      List<Author> authors,
      List<Version> versions,
      List<Certificate> certificates,
      List<Transfer> transferHistory,
      String etag) {}
}
