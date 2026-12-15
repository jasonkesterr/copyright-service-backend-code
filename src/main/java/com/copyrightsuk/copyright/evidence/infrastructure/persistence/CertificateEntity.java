package com.copyrightsuk.copyright.evidence.infrastructure.persistence;

import com.copyrightsuk.copyright.shared.utility.VersionedEntity;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@org.hibernate.annotations.DynamicUpdate
@Table(schema = "evidence", name = "evidence_certificate")
public class CertificateEntity extends VersionedEntity {
  public String scopeKey;
  public String registrationId;
  public String versionId;
  public int versionNumber;
  public String ownerId;
  public String referenceNumber;
  public String code;
  public String status = "PROCESSING";
  public Instant issuedAt;

  @Column(columnDefinition = "text")
  public String manifest;

  public String manifestSha256;
  public String manifestSha512;
  public String timestampKey;
  public String timestampVersion;
  public String manifestKey;
  public String manifestVersion;
  public String certificateKey;
  public String certificateVersion;
  public String bucket;
}
