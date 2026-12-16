package com.copyrightsuk.copyright.upload;

import com.copyrightsuk.copyright.registration.RegistrationApi.FileReference;
import com.copyrightsuk.copyright.upload.api.dto.request.UploadRequests.*;
import com.copyrightsuk.copyright.upload.api.dto.response.UploadResponses.*;
import java.util.List;

public interface UploadApi {
  Initialized init(String owner, Init request);

  Completed complete(String owner, String id, Complete request);

  record Snapshot(Status value, String etag) {}

  Snapshot status(String owner, String id);

  Refreshed refresh(String owner, String id, Refresh request);

  void abort(String owner, String id, String etag);

  EvidenceDraft draft(String owner, String registrationId);

  EvidenceFile evidence(String owner, String uploadId, String registrationId);

  EvidenceFile evidenceFile(String uploadId);

  List<FileReference> readyFiles(String owner, String versionId);

  void verifyStaged();

  void reconcileExpired();

  record EvidenceDraft(String evidenceDraftId, String status) {}

  record EvidenceFile(
      String id,
      String ownerId,
      String registrationId,
      String fileName,
      String status,
      String bucket,
      String key,
      String storageVersion,
      long byteSize) {}
}
