package com.copyrightsuk.copyright.registration.api.controller;

import com.copyrightsuk.copyright.registration.RegistrationApi;
import com.copyrightsuk.copyright.registration.api.dto.request.RegistrationRequests.*;
import com.copyrightsuk.copyright.shared.security.Actor;
import com.copyrightsuk.copyright.shared.utility.Command;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/registrations")
public class RegistrationController {
  private final RegistrationApi service;

  public RegistrationController(RegistrationApi service) {
    this.service = service;
  }

  private String owner() {
    var actor = Actor.current();
    actor.verified();
    return actor.id();
  }

  @GetMapping
  public Object list(
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String category,
      @RequestParam(required = false) String q,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "20") int pageSize,
      @RequestParam(defaultValue = "createdAt,desc") String sort) {
    return service.list(owner(), status, category, q, page, pageSize, sort);
  }

  @GetMapping("/{registrationId}")
  public ResponseEntity<?> detail(@PathVariable String registrationId) {
    var value = service.detail(owner(), registrationId);
    return ResponseEntity.ok().eTag(value.etag()).body(value);
  }

  @PostMapping
  @Command
  public ResponseEntity<?> create(@Valid @RequestBody Create request) {
    return ResponseEntity.status(201).body(service.create(owner(), request));
  }

  @PatchMapping("/{registrationId}")
  @Command
  public ResponseEntity<?> edit(
      @PathVariable String registrationId,
      @RequestHeader(value = "If-Match", required = false) String etag,
      @Valid @RequestBody Edit request) {
    var v = service.edit(owner(), registrationId, etag, request);
    return ResponseEntity.ok().eTag(v.etag()).body(v);
  }

  @DeleteMapping("/{registrationId}")
  @Command
  public ResponseEntity<Void> delete(
      @PathVariable String registrationId,
      @RequestHeader(value = "If-Match", required = false) String etag) {
    service.cancel(owner(), registrationId, etag);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/{registrationId}/updates")
  @Command
  public ResponseEntity<?> update(
      @PathVariable String registrationId, @Valid @RequestBody Update request) {
    return ResponseEntity.status(201).body(service.update(owner(), registrationId, request));
  }

  @PostMapping("/{registrationId}/renewals")
  @Command
  public Object renewal(@PathVariable String registrationId, @Valid @RequestBody Renewal request) {
    return service.renewal(owner(), registrationId, request.extensionYears());
  }

  @GetMapping("/{registrationId}/versions/{versionId}")
  public ResponseEntity<?> version(
      @PathVariable String registrationId, @PathVariable String versionId) {
    return ResponseEntity.ok()
        .eTag(service.target(owner(), versionId, false).etag())
        .body(service.version(owner(), registrationId, versionId));
  }

  @DeleteMapping("/{registrationId}/versions/{versionId}/files/{fileId}")
  @Command
  public ResponseEntity<Void> removeFile(
      @PathVariable String registrationId,
      @PathVariable String versionId,
      @PathVariable String fileId,
      @RequestHeader(value = "If-Match", required = false) String etag) {
    service.removeFile(owner(), registrationId, versionId, fileId, etag);
    return ResponseEntity.noContent().build();
  }
}
