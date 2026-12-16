package com.copyrightsuk.copyright.transfer.api.controller;

import com.copyrightsuk.copyright.shared.security.Actor;
import com.copyrightsuk.copyright.shared.utility.Command;
import com.copyrightsuk.copyright.transfer.TransferApi;
import com.copyrightsuk.copyright.transfer.api.dto.request.TransferRequests.*;
import com.copyrightsuk.copyright.upload.*;
import jakarta.validation.Valid;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class TransferController {
  private final TransferApi transfers;
  private final UploadApi uploads;
  private final StorageApi storage;
  private final java.time.Clock clock;

  public TransferController(
      TransferApi transfers, UploadApi uploads, StorageApi storage, java.time.Clock clock) {
    this.transfers = transfers;
    this.uploads = uploads;
    this.storage = storage;
    this.clock = clock;
  }

  @PostMapping("/api/v1/registrations/{registrationId}/transfers")
  @Command
  public ResponseEntity<?> create(
      @PathVariable String registrationId, @Valid @RequestBody Create r) {
    return ResponseEntity.status(201).body(transfers.create(Actor.current(), registrationId, r));
  }

  @PostMapping("/api/v1/transfers/{transferId}/accept")
  @Command
  public Object accept(@PathVariable String transferId, @Valid @RequestBody Accept r) {
    return transfers.accept(Actor.current(), transferId, r);
  }

  @PostMapping("/api/v1/transfers/{transferId}/cancel")
  @Command
  public Object cancel(@PathVariable String transferId, @Valid @RequestBody Cancel r) {
    return transfers.cancel(Actor.current(), transferId, r);
  }

  @PostMapping("/api/v1/transfer-evidence/drafts")
  @Command
  public ResponseEntity<?> draft(@Valid @RequestBody Draft r) {
    var a = Actor.current();
    a.verified();
    a.stepUp(clock, java.time.Duration.ofMinutes(10));
    return ResponseEntity.status(201).body(uploads.draft(a.id(), r.registrationId()));
  }

  @GetMapping("/api/v1/transfers/{transferId}")
  public Object detail(@PathVariable String transferId) {
    return transfers.detail(Actor.current(), transferId);
  }

  @GetMapping("/api/v1/transfers")
  public Object list(
      @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "20") int pageSize) {
    return transfers.list(Actor.current(), status, page, pageSize, false);
  }

  @PostMapping("/api/v1/transfers/{transferId}/resend-invitation")
  @Command
  public ResponseEntity<?> resend(@PathVariable String transferId) {
    transfers.resend(Actor.current(), transferId);
    return ResponseEntity.accepted().body(java.util.Map.of("accepted", true));
  }

  @GetMapping("/api/v1/admin/transfers")
  public Object queue(
      @RequestParam(defaultValue = "PENDING_ADMIN_REVIEW") String status,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "20") int pageSize) {
    return transfers.list(Actor.current(), status, page, pageSize, true);
  }

  @PostMapping("/api/v1/admin/transfers/{transferId}/verify")
  @Command
  public Object verify(@PathVariable String transferId, @Valid @RequestBody Verify r) {
    return transfers.verify(Actor.current(), transferId, r);
  }

  @GetMapping("/api/v1/admin/transfers/{transferId}/evidence/{fileId}")
  public ResponseEntity<?> evidence(@PathVariable String transferId, @PathVariable String fileId) {
    var f = transfers.evidence(Actor.current(), transferId, fileId);
    return ResponseEntity.ok()
        .header("Content-Disposition", "attachment; filename=transfer-evidence.bin")
        .header("X-Content-Type-Options", "nosniff")
        .contentType(org.springframework.http.MediaType.APPLICATION_OCTET_STREAM)
        .body(new InputStreamResource(storage.read(f.bucket(), f.key(), f.storageVersion())));
  }
}
