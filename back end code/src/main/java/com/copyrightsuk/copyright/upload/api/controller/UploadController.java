package com.copyrightsuk.copyright.upload.api.controller;

import com.copyrightsuk.copyright.shared.security.Actor;
import com.copyrightsuk.copyright.shared.utility.Command;
import com.copyrightsuk.copyright.upload.UploadApi;
import com.copyrightsuk.copyright.upload.api.dto.request.UploadRequests.*;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/uploads/multipart")
public class UploadController {
  private final UploadApi service;

  public UploadController(UploadApi service) {
    this.service = service;
  }

  private String owner() {
    var a = Actor.current();
    a.verified();
    return a.id();
  }

  @PostMapping("/init")
  @Command
  public ResponseEntity<?> init(@Valid @RequestBody Init r) {
    return ResponseEntity.status(201).body(service.init(owner(), r));
  }

  @PostMapping("/{uploadId}/complete")
  @Command
  public ResponseEntity<?> complete(@PathVariable String uploadId, @Valid @RequestBody Complete r) {
    var result = service.complete(owner(), uploadId, r);
    if (result.status().equals("QUARANTINED"))
      return ResponseEntity.status(422)
          .body(
              com.copyrightsuk.copyright.shared.exception.ErrorEnvelope.of(
                  "SIZE_MISMATCH",
                  "Stored length differs from declared length",
                  org.slf4j.MDC.get("requestId")));
    return ResponseEntity.ok(result);
  }

  @GetMapping("/{uploadId}")
  public Object status(@PathVariable String uploadId) {
    var snapshot = service.status(owner(), uploadId);
    return ResponseEntity.ok().eTag(snapshot.etag()).body(snapshot.value());
  }

  @PostMapping("/{uploadId}/parts/refresh")
  @Command
  public Object refresh(@PathVariable String uploadId, @Valid @RequestBody Refresh r) {
    return service.refresh(owner(), uploadId, r);
  }

  @DeleteMapping("/{uploadId}")
  @Command
  public ResponseEntity<Void> abort(
      @PathVariable String uploadId,
      @RequestHeader(value = "If-Match", required = false) String etag) {
    service.abort(owner(), uploadId, etag);
    return ResponseEntity.noContent().build();
  }
}
