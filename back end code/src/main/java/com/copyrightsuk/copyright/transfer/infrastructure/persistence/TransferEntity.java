package com.copyrightsuk.copyright.transfer.infrastructure.persistence;

import com.copyrightsuk.copyright.shared.utility.VersionedEntity;
import com.copyrightsuk.copyright.shared.validation.Address;
import jakarta.persistence.*;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(schema = "transfer", name = "ownership_transfer")
public class TransferEntity extends VersionedEntity {
  public String registrationId;
  public String initiatorId;
  public String transferType;
  public String status;
  public String toName;
  public String toEmail;
  public String reason;
  public String evidenceUploadId;
  public String toOrganization;

  @JdbcTypeCode(SqlTypes.JSON)
  public Address toAddress;

  public String reviewerId;
  public String complianceNotes;
  public boolean paid;
  public String orderId;
  public String invitationHash;
  public Instant invitationExpiresAt;
  public Instant lastInvitationAt;
  public Instant completedAt;
  public String priorStatus;
}
