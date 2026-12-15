package com.copyrightsuk.copyright.fulfillment.api.controller;

import com.copyrightsuk.copyright.orders.OrdersApi;
import com.copyrightsuk.copyright.orders.api.dto.request.OrderRequests.Dispatch;
import com.copyrightsuk.copyright.shared.security.Actor;
import com.copyrightsuk.copyright.shared.utility.Command;
import jakarta.validation.Valid;
import java.util.LinkedHashMap;
import org.springframework.http.ResponseEntity;
import tools.jackson.databind.ObjectMapper;
import org.springframework.web.bind.annotation.*;

@RestController
public class FulfillmentController {
  private final OrdersApi orders;

  private final ObjectMapper json;

  public FulfillmentController(OrdersApi orders, ObjectMapper json) {
    this.json = json;
    this.orders = orders;
  }

  @GetMapping("/api/v1/admin/orders")
  public ResponseEntity<?> queue(
      @RequestParam(defaultValue = "PAID_PENDING_FULFILLMENT") String status,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "20") int pageSize) {
    Actor.current().role("FULFILLMENT_OPS");
    var queue = orders.list(null, status, page, pageSize, "createdAt,asc", true);
    // Read the version from the same snapshot as the displayed order.
    var versions = new LinkedHashMap<String, String>();
    queue.items().forEach(order -> versions.put(order.orderId(), order.etag()));
    return ResponseEntity.ok()
        .header("X-Order-ETags", json.writeValueAsString(versions))
        .body(queue);
  }

  @PatchMapping("/api/v1/admin/orders/{orderId}/fulfill")
  @Command
  public Object dispatch(
      @PathVariable String orderId,
      @RequestHeader(value = "If-Match", required = false) String etag,
      @Valid @RequestBody Dispatch r) {
    return orders.dispatch(Actor.current(), orderId, etag, r);
  }
}
