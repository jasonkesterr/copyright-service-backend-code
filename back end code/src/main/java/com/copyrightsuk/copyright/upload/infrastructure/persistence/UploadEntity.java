package com.copyrightsuk.copyright.upload.infrastructure.persistence;

import com.copyrightsuk.copyright.shared.utility.VersionedEntity;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(schema = "upload", name = "upload_session")
public class UploadEntity extends VersionedEntity {
  public String ownerId;
  public String targetType;
  public String targetId;
  public String registrationId;
  public String fileName;
  public String mimeType;
  public long byteSize;
  public String clientSha256;
  public String sha256;
  public String sha512;
  public String status = "UPLOADING";
  public String storageKey;
  public String providerUploadId;
  public String storageVersion;
  public Instant expiresAt;
  public long partSizeBytes;
  public Instant verificationLease;
  public boolean reservationReleased;
}
