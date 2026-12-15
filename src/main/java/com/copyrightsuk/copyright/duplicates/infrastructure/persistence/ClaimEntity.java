package com.copyrightsuk.copyright.duplicates.infrastructure.persistence;

import com.copyrightsuk.copyright.shared.utility.VersionedEntity;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(schema = "duplicates", name = "download_claim")
public class ClaimEntity extends VersionedEntity {
  public String grantId, binding;
  public Instant expiresAt, consumedAt;
}
