package com.copyrightsuk.copyright.audit.infrastructure.persistence;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(schema = "audit", name = "audit_event")
public class AuditEntry {
  @Id public String id;
  public String actorId;
  public String action;
  public String resourceId;
  public Instant occurredAt;
  public String requestId;
  public String outcome;

  protected AuditEntry() {}

  public AuditEntry(
      String actor, String action, String resource, String request, String outcome, Instant time) {
    this.id = java.util.UUID.randomUUID().toString();
    this.actorId = actor;
    this.action = action;
    this.resourceId = resource;
    this.requestId = request;
    this.outcome = outcome;
    this.occurredAt = time;
  }
}
