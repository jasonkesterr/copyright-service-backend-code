package com.copyrightsuk.copyright.audit.api.controller;

import com.copyrightsuk.copyright.audit.application.service.AuditReader;
import com.copyrightsuk.copyright.shared.utility.PageResponse;
import java.time.Instant;
import org.springframework.web.bind.annotation.*;

@RestController
public class AuditController {
  private final AuditReader reader;

  public AuditController(AuditReader reader) {
    this.reader = reader;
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
    PageResponse.pageable(page, pageSize, "occurredAt,desc", java.util.Set.of("occurredAt"));
    return reader.list(resourceId, from, to, page, pageSize);
  }
}
