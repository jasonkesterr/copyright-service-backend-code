package com.copyrightsuk.copyright.registration;

import com.copyrightsuk.copyright.registration.api.dto.request.RegistrationRequests.*;
import com.copyrightsuk.copyright.registration.api.dto.response.RegistrationResponses.*;
import com.copyrightsuk.copyright.registration.api.dto.response.RegistrationResponses.Renewal;
import com.copyrightsuk.copyright.shared.utility.PageResponse;
import java.time.Instant;
import java.util.List;

public interface RegistrationApi {
  Created create(String owner, Create request);

  Detail detail(String owner, String id);

  PageResponse<Summary> list(
      String owner, String status, String category, String q, int page, int size, String sort);

  Detail edit(String owner, String id, String etag, Edit request);

  void cancel(String owner, String id, String etag);

  Updated update(String owner, String id, Update request);

  Renewal renewal(String owner, String id, int years);

  Version version(String owner, String registrationId, String versionId);

  Target target(String owner, String versionId, boolean editable);

  void attach(String owner, String versionId, FileReference file);

  void updateFile(String versionId, FileReference file);

  void removeFile(
      String owner, String registrationId, String versionId, String fileId, String etag);

  List<FileReference> files(String owner, String versionId);

  Snapshot snapshot(String owner, String id);

  void freeze(String owner, String registrationId, String versionId, String orderId);

  void unfreeze(String registrationId, String orderId);

  void beginProcessing(String registrationId, String versionId, String orderId);

  void seal(
      String registrationId,
      String versionId,
      String orderId,
      int termYears,
      String hash256,
      String hash512,
      String timestamp,
      Certificate certificate);

  void quarantine(String registrationId, String versionId);

  void extend(String registrationId, String orderItemId, int years);

  void beginTransfer(String owner, String registrationId, String transferId);

  void cancelTransfer(String registrationId, String transferId);

  void changeOwner(
      String registrationId, String transferId, String oldOwner, String newOwner, Transfer history);

  void recordTransfer(String registrationId, Transfer transfer);

  void addCertificate(String owner, String registrationId, Certificate certificate);

  record Renewed(String registrationId, Instant until, List<FileReference> files) {}

  record Withdrawn(String registrationId, String fileId) {}

  record Target(
      String registrationId, String versionId, String ownerId, String status, String etag) {}

  record Snapshot(
      String id,
      String ownerId,
      String title,
      String status,
      String currentVersionId,
      Instant expiresAt,
      String transferId,
      String frozenBy) {}

  @jakarta.persistence.Embeddable
  record FileReference(
      String id,
      String fileName,
      String mimeType,
      long byteSize,
      String sha256,
      String sha512,
      String status,
      String bucket,
      String key,
      String storageVersion) {}
}
