package com.copyrightsuk.copyright.registration.infrastructure.persistence;

import com.copyrightsuk.copyright.registration.RegistrationApi.FileReference;
import com.copyrightsuk.copyright.shared.utility.VersionedEntity;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.*;

@Entity
@Table(
    schema = "registration",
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

  @ElementCollection
  @CollectionTable(
      schema = "registration",
      name = "version_file",
      joinColumns = @JoinColumn(name = "version_id"))
  @OrderColumn(name = "position")
  public List<FileReference> files = new ArrayList<>();
}
