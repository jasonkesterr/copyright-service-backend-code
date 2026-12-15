package com.copyrightsuk.copyright.duplicates.api.controller;

import com.copyrightsuk.copyright.duplicates.application.service.DuplicateService;
import com.copyrightsuk.copyright.shared.security.Actor;
import com.copyrightsuk.copyright.shared.utility.Command;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

@RestController
@RequestMapping("/api/v1/registrations/{registrationId}/duplicates/{grantId}")
public class DuplicateController {
  private final DuplicateService service;

  public DuplicateController(DuplicateService service) {
    this.service = service;
  }

  @PostMapping("/claim")
  @Command
  public Object claim(@PathVariable String registrationId, @PathVariable String grantId) {
    return service.claim(Actor.current(), registrationId, grantId);
  }

  @GetMapping("/download")
  public ResponseEntity<StreamingResponseBody> download(
      @PathVariable String registrationId, @PathVariable String grantId) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("application/zip"))
        .header("Content-Disposition", "attachment; filename=deposit.zip")
        .body(service.download(Actor.current(), registrationId, grantId));
  }
}
