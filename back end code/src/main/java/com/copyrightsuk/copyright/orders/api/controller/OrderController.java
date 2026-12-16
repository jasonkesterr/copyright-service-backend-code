package com.copyrightsuk.copyright.orders.api.controller;

import com.copyrightsuk.copyright.account.AccountApi;
import com.copyrightsuk.copyright.orders.*;
import com.copyrightsuk.copyright.orders.api.dto.request.OrderRequests.*;
import com.copyrightsuk.copyright.shared.security.Actor;
import com.copyrightsuk.copyright.shared.utility.Command;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {
  private final OrdersApi orders;
  private final GrantReader grants;

  private final AccountApi accounts;

  public OrderController(OrdersApi orders, GrantReader grants, AccountApi accounts) {
    this.accounts = accounts;
    this.orders = orders;
    this.grants = grants;
  }

  private String owner() {
    var a = Actor.current();
    a.verified();
    return a.id();
  }

  @PostMapping
  @Command
  public ResponseEntity<?> create(@Valid @RequestBody Create r) {
    var actor = Actor.current();
    actor.verified();
    accounts.profile(actor);
    return ResponseEntity.status(201).body(orders.create(actor.id(), r));
  }

  @GetMapping
  public Object list(
      @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "20") int pageSize,
      @RequestParam(defaultValue = "createdAt,desc") String sort) {
    return orders.list(owner(), status, page, pageSize, sort, false);
  }

  @GetMapping("/{orderId}")
  public ResponseEntity<?> detail(@PathVariable String orderId) {
    var detail = orders.detail(owner(), orderId);
    return ResponseEntity.ok()
        .eTag(orders.etag(owner(), orderId, false))
        .body(detail.withGrants(grants.forOrder(owner(), orderId)));
  }

  @PostMapping("/{orderId}/payment/retry")
  @Command
  public Object retry(@PathVariable String orderId) {
    return orders.retry(owner(), orderId);
  }

  @PostMapping("/{orderId}/cancel")
  @Command
  public Object cancel(@PathVariable String orderId, @Valid @RequestBody Cancel r) {
    return orders.cancel(owner(), orderId, r);
  }

  @GetMapping("/{orderId}/receipt")
  public ResponseEntity<byte[]> receipt(@PathVariable String orderId) {
    return ResponseEntity.ok()
        .contentType(org.springframework.http.MediaType.APPLICATION_PDF)
        .header("Content-Disposition", "attachment; filename=receipt.pdf")
        .body(orders.receipt(owner(), orderId));
  }

  @GetMapping("/{orderId}/duplicate-grants")
  public Object grants(@PathVariable String orderId) {
    orders.detail(owner(), orderId);
    return java.util.Map.of("items", grants.forOrder(owner(), orderId));
  }
}
