package com.copyrightsuk.copyright.checkout.api.controller;

import com.copyrightsuk.copyright.checkout.CheckoutApi;
import com.copyrightsuk.copyright.checkout.api.dto.request.CheckoutRequests.Quote;
import com.copyrightsuk.copyright.shared.security.Actor;
import com.copyrightsuk.copyright.shared.utility.Command;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
public class CheckoutController {
  private final CheckoutApi checkout;

  public CheckoutController(CheckoutApi checkout) {
    this.checkout = checkout;
  }

  @PostMapping("/api/v1/checkout/quote")
  @Command
  public Object quote(@Valid @RequestBody Quote r) {
    var actor = Actor.current();
    actor.verified();
    return checkout.quote(actor.id(), r.items(), r.shippingCountryCode());
  }
}
