package com.copyrightsuk.copyright.evidence.api.controller;

import com.copyrightsuk.copyright.evidence.EvidenceApi;
import com.copyrightsuk.copyright.shared.security.Actor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class CertificateController {
  private final EvidenceApi evidence;

  public CertificateController(EvidenceApi evidence) {
    this.evidence = evidence;
  }

  @GetMapping("/api/v1/registrations/{registrationId}/certificate")
  public ResponseEntity<byte[]> certificate(
      @PathVariable String registrationId, @RequestParam(required = false) Integer versionNumber) {
    return ResponseEntity.ok()
        .contentType(org.springframework.http.MediaType.APPLICATION_PDF)
        .header("Content-Disposition", "attachment; filename=certificate.pdf")
        .body(evidence.certificate(Actor.current().id(), registrationId, versionNumber));
  }

  @GetMapping("/api/v1/public/verify/{certificateCode}")
  public Object verify(@PathVariable String certificateCode) {
    return evidence.verify(certificateCode);
  }
}
