package com.copyrightsuk.copyright.payment.api.controller;

import com.copyrightsuk.copyright.orders.OrdersApi;
import com.copyrightsuk.copyright.orders.api.dto.request.OrderRequests.Reason;
import com.copyrightsuk.copyright.payment.application.service.WebhookService;
import com.copyrightsuk.copyright.shared.security.Actor;
import com.copyrightsuk.copyright.shared.utility.Command;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class PaymentController {
  private final WebhookService webhooks;
  private final OrdersApi orders;

  public PaymentController(WebhookService webhooks, OrdersApi orders) {
    this.webhooks = webhooks;
    this.orders = orders;
  }

  @PostMapping("/api/v1/webhooks/payment")
  public Object webhook(
      @RequestBody byte[] raw,
      @RequestHeader(value = "Stripe-Signature", required = false) String signature) {
    webhooks.accept(raw, signature);
    return java.util.Map.of("received", true);
  }

  @PostMapping("/api/v1/admin/orders/{orderId}/reconcile")
  @Command
  public ResponseEntity<?> reconcile(@PathVariable String orderId, @Valid @RequestBody Reason r) {
    return ResponseEntity.accepted()
        .body(
            java.util.Map.of(
                "jobId",
                orders.reconcileJob(Actor.current(), orderId, r.reason()),
                "status",
                "QUEUED"));
  }
}
