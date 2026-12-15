package com.copyrightsuk.copyright.upload.infrastructure.persistence;

import com.copyrightsuk.copyright.shared.utility.VersionedEntity;
import jakarta.persistence.*;

@Entity
@Table(schema = "upload", name = "transfer_evidence_draft")
public class EvidenceDraftEntity extends VersionedEntity {
  public String ownerId;
  public String registrationId;
  public String status = "DRAFT";
}
