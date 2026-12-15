package com.copyrightsuk.copyright.registration.infrastructure.persistence;

import com.copyrightsuk.copyright.registration.api.dto.request.RegistrationRequests.Category;
import com.copyrightsuk.copyright.registration.api.dto.response.RegistrationResponses.*;
import com.copyrightsuk.copyright.shared.utility.VersionedEntity;
import com.copyrightsuk.copyright.shared.validation.Author;
import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "registration")
public class RegistrationEntity extends VersionedEntity {
  @Column(nullable = false)
  public String ownerId;

  public String referenceNumber;

  @Column(nullable = false)
  public String title;

  @Enumerated(EnumType.STRING)
  public Category category;

  public String description;
  public LocalDate creationDate;

  @JdbcTypeCode(SqlTypes.JSON)
  public List<Author> authors = new ArrayList<>();

  public String status = "DRAFT";
  public int currentVersionNumber = 1;
  public Instant originalRegisteredAt;
  public Instant expiresAt;
  public String frozenBy;
  public String transferId;
  public String priorStatus;

  @JdbcTypeCode(SqlTypes.JSON)
  public List<Certificate> certificates = new ArrayList<>();

  @JdbcTypeCode(SqlTypes.JSON)
  public List<Transfer> transferHistory = new ArrayList<>();

  @JdbcTypeCode(SqlTypes.JSON)
  public List<String> formerOwners = new ArrayList<>();

  @JdbcTypeCode(SqlTypes.JSON)
  public List<String> appliedRenewals = new ArrayList<>();
}
