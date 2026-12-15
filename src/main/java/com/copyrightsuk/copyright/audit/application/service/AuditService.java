package com.copyrightsuk.copyright.audit.application.service;

import com.copyrightsuk.copyright.audit.*;
import com.copyrightsuk.copyright.audit.infrastructure.persistence.*;
import com.copyrightsuk.copyright.audit.infrastructure.repository.*;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService implements AuditApi {
  private final AuditRepository repository;
  private final Clock clock;

  public AuditService(AuditRepository repository, Clock clock) {
    this.repository = repository;
    this.clock = clock;
  }

  @Transactional
  public void record(String actor, String action, String resource, String outcome) {
    repository.save(
        new AuditEntry(
            actor,
            action,
            resource,
            java.util.Optional.ofNullable(org.slf4j.MDC.get("requestId")).orElse("background"),
            outcome,
            clock.instant()));
  }
}
