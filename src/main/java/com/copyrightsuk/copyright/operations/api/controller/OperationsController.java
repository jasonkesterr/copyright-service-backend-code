package com.copyrightsuk.copyright.operations.api.controller;

import com.copyrightsuk.copyright.audit.AuditApi;
import com.copyrightsuk.copyright.shared.security.Actor;
import com.copyrightsuk.copyright.shared.utility.*;
import jakarta.validation.constraints.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class OperationsController {
  private final DurableJobs jobs;
  private final AuditApi audit;
  private final java.time.Clock clock;

  public OperationsController(DurableJobs jobs, AuditApi audit, java.time.Clock clock) {
    this.jobs = jobs;
    this.audit = audit;
    this.clock = clock;
  }

  public record Retry(@NotBlank @Size(max = 5000) String reason) {}

  @PostMapping("/api/v1/admin/jobs/{jobId}/retry")
  @Command
  public ResponseEntity<?> retry(
      @PathVariable String jobId, @jakarta.validation.Valid @RequestBody Retry r) {
    var a = Actor.current();
    a.role("OPERATIONS_ADMIN");
    a.stepUp(clock, java.time.Duration.ofMinutes(10));
    jobs.retry(jobId);
    audit.record(a.id(), "JOB_RETRY", jobId, "QUEUED");
    return ResponseEntity.accepted().body(java.util.Map.of("jobId", jobId, "status", "QUEUED"));
  }
}
