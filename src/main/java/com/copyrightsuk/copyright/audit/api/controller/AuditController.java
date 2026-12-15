package com.copyrightsuk.copyright.audit.api.controller;

import com.copyrightsuk.copyright.audit.infrastructure.repository.AuditRepository;
import com.copyrightsuk.copyright.shared.utility.PageResponse;
import java.time.Instant;
import org.springframework.web.bind.annotation.*;

@RestController
public class AuditController {
  private final AuditRepository repository;

  public AuditController(AuditRepository repository) {
    this.repository = repository;
  }

  public record Event(
      String eventId,
      String actorId,
      String action,
      String resourceId,
      Instant occurredAt,
      String requestId,
      String outcome) {}

  @GetMapping("/api/v1/admin/audit-events")
  public PageResponse<Event> list(
      @RequestParam(required = false) String resourceId,
      @RequestParam(required = false) Instant from,
      @RequestParam(required = false) Instant to,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "20") int pageSize) {
    if (from != null && to != null && from.isAfter(to))
      throw new com.copyrightsuk.copyright.shared.exception.ApiException(
          400, "INVALID_RANGE", "from must precede to");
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
