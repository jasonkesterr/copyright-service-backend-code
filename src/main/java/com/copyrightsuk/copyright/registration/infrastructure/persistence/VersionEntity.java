package com.copyrightsuk.copyright.registration.infrastructure.persistence;

import com.copyrightsuk.copyright.registration.RegistrationApi.FileReference;
import com.copyrightsuk.copyright.shared.utility.VersionedEntity;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(
    name = "registration_version",
    uniqueConstraints = @UniqueConstraint(columnNames = {"registration_id", "version_number"}))
public class VersionEntity extends VersionedEntity {
  public String registrationId;
  public int versionNumber;
  public String status = "DRAFT";
  public String revisionNotes;
  public Instant depositedAt;
  public String manifestSha256;
  public String manifestSha512;
  public String timestampTokenRef;

  @JdbcTypeCode(SqlTypes.JSON)
  public List<FileReference> files = new ArrayList<>();
}
