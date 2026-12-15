package com.copyrightsuk.copyright.account.api.controller;

import com.copyrightsuk.copyright.account.AccountApi;
import com.copyrightsuk.copyright.account.api.dto.request.AccountRequests.*;
import com.copyrightsuk.copyright.shared.security.Actor;
import com.copyrightsuk.copyright.shared.utility.Command;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/account/profile")
public class AccountController {
  private final AccountApi accounts;

  public AccountController(AccountApi accounts) {
    this.accounts = accounts;
  }

  @GetMapping
  public ResponseEntity<?> profile() {
    var actor = Actor.current();
    var profile = accounts.profile(actor);
    return ResponseEntity.ok().eTag(accounts.etag(actor)).body(profile);
  }

  @PatchMapping
  @Command
  public ResponseEntity<?> edit(
      @RequestHeader(value = "If-Match", required = false) String etag,
      @Valid @RequestBody Edit request) {
    var actor = Actor.current();
    var result = accounts.update(actor, etag, request);
    return ResponseEntity.ok().eTag(accounts.etag(actor)).body(result);
  }
}
