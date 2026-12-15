package com.copyrightsuk.copyright.registration.infrastructure.persistence;

import com.copyrightsuk.copyright.registration.api.dto.request.RegistrationRequests.Category;
import com.copyrightsuk.copyright.registration.api.dto.response.RegistrationResponses.*;
import com.copyrightsuk.copyright.shared.utility.VersionedEntity;
import com.copyrightsuk.copyright.shared.validation.Author;
import jakarta.persistence.*;
import java.time.*;
import java.util.*;

@Entity
@Table(schema = "registration", name = "registration")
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

  @ElementCollection
  @CollectionTable(
      schema = "registration",
      name = "work_author",
      joinColumns = @JoinColumn(name = "registration_id"))
  @OrderColumn(name = "position")
  public List<Author> authors = new ArrayList<>();

  public String status = "DRAFT";
  public int currentVersionNumber = 1;
  public Instant originalRegisteredAt;
  public Instant expiresAt;
  public String frozenBy;
  public String transferId;
  public String priorStatus;

  @ElementCollection
  @CollectionTable(
      schema = "registration",
      name = "certificate_summary",
      joinColumns = @JoinColumn(name = "registration_id"))
  @OrderColumn(name = "position")
  public List<Certificate> certificates = new ArrayList<>();

  @ElementCollection
  @CollectionTable(
      schema = "registration",
      name = "ownership_history",
      joinColumns = @JoinColumn(name = "registration_id"))
  @OrderColumn(name = "position")
  @AttributeOverride(name = "registrationId", column = @Column(name = "registration_id_copy"))
  public List<Transfer> transferHistory = new ArrayList<>();

  @ElementCollection
  @CollectionTable(
      schema = "registration",
      name = "former_owner",
      joinColumns = @JoinColumn(name = "registration_id"))
  @OrderColumn(name = "position")
  @Column(name = "subject")
  public List<String> formerOwners = new ArrayList<>();

  @ElementCollection
  @CollectionTable(
      schema = "registration",
      name = "renewal",
      joinColumns = @JoinColumn(name = "registration_id"))
  @OrderColumn(name = "position")
  @Column(name = "order_item_id")
  public List<String> appliedRenewals = new ArrayList<>();
}
