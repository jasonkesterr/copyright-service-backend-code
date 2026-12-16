package com.copyrightsuk.copyright.audit.application.service;

import com.copyrightsuk.copyright.audit.*;
import com.copyrightsuk.copyright.audit.api.controller.AuditController.Event;
import com.copyrightsuk.copyright.audit.infrastructure.persistence.*;
import com.copyrightsuk.copyright.audit.infrastructure.repository.*;
import com.copyrightsuk.copyright.shared.utility.PageResponse;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
    name = "copyright.audit.remote",
    havingValue = "false",
    matchIfMissing = true)
public class AuditService implements AuditApi, AuditReader {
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

  @Override
  @Transactional(readOnly = true)
  public PageResponse<Event> list(
      String resourceId, Instant from, Instant to, int page, int pageSize) {
    return PageResponse.from(
        repository.findAll(
            (root, q, cb) -> {
              var predicates = new java.util.ArrayList<jakarta.persistence.criteria.Predicate>();
              if (resourceId != null) predicates.add(cb.equal(root.get("resourceId"), resourceId));
              if (from != null)
                predicates.add(cb.greaterThanOrEqualTo(root.get("occurredAt"), from));
              if (to != null) predicates.add(cb.lessThanOrEqualTo(root.get("occurredAt"), to));
              return cb.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
            },
            PageResponse.pageable(
                page, pageSize, "occurredAt,desc", java.util.Set.of("occurredAt"))),
        a ->
            new Event(
                a.id, a.actorId, a.action, a.resourceId, a.occurredAt, a.requestId, a.outcome));
  }
}
