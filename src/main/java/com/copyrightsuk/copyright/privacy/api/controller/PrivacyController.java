package com.copyrightsuk.copyright.privacy.api.controller;

import com.copyrightsuk.copyright.privacy.application.service.PrivacyService;
import com.copyrightsuk.copyright.shared.security.Actor;
import com.copyrightsuk.copyright.shared.utility.Command;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/account/privacy")
public class PrivacyController {
  private final PrivacyService service;

  public PrivacyController(PrivacyService s) {
    service = s;
  }

  public record Erasure(@jakarta.validation.constraints.Size(max = 5000) String reason) {}

  @PostMapping("/exports")
  @Command
  public ResponseEntity<?> export() {
    return ResponseEntity.accepted().body(service.request(Actor.current(), "EXPORT", null));
  }

  @GetMapping("/exports/{requestId}")
  public Object status(@PathVariable String requestId) {
    return service.get(Actor.current(), requestId);
  }

  @PostMapping("/erasure-requests")
  @Command
  public ResponseEntity<?> erase(@jakarta.validation.Valid @RequestBody Erasure request) {
    return ResponseEntity.accepted()
        .body(service.request(Actor.current(), "ERASURE", request.reason()));
  }
}
