package com.copyrightsuk.copyright.privacy.infrastructure.persistence;

import com.copyrightsuk.copyright.shared.utility.VersionedEntity;
import jakarta.persistence.*;

@Entity
@Table(schema = "privacy", name = "privacy_request")
public class PrivacyRequestEntity extends VersionedEntity {
  public String ownerId, kind, status = "QUEUED", encryptedReason, storageKey, storageVersion;
  public java.time.Instant expiresAt;
}
