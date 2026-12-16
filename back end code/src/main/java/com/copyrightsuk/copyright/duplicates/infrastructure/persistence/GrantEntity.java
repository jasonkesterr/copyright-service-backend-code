package com.copyrightsuk.copyright.duplicates.infrastructure.persistence;

import com.copyrightsuk.copyright.shared.utility.VersionedEntity;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(schema = "duplicates", name = "download_grant")
public class GrantEntity extends VersionedEntity {
  public String orderId, itemId, ownerId, registrationId, versionId;
  public Instant expiresAt;
  public int maxDownloads, downloadCount;
}
