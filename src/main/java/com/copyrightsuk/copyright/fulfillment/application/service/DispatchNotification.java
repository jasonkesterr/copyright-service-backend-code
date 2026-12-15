package com.copyrightsuk.copyright.fulfillment.application.service;

import com.copyrightsuk.copyright.account.AccountApi;
import com.copyrightsuk.copyright.orders.OrdersApi;
import com.copyrightsuk.copyright.shared.utility.JobHandler;
import com.copyrightsuk.copyright.shared.utility.NotificationSender;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

@Component
public class DispatchNotification implements JobHandler {
  private final AccountApi accounts;
  private final OrdersApi orders;
  private final NotificationSender sender;

  public DispatchNotification(AccountApi accounts, OrdersApi orders, NotificationSender sender) {
    this.accounts = accounts;
    this.orders = orders;
    this.sender = sender;
  }

  @Override
  public String type() {
    return "DISPATCH_NOTIFICATION";
  }

  @Override
  public void handle(String id, JsonNode payload) {
    var owner = payload.path("ownerId").asText();
    var order = orders.detail(owner, payload.path("orderId").asText());
    var recipient = accounts.internalProfile(owner);
    if (!recipient.emailVerified() || order.trackingNumber() == null) {
      throw new IllegalStateException("Dispatch details are incomplete");
    }
    sender.send(
        recipient.email(),
        "Your Copyrights UK order has been dispatched",
        "Order " + order.orderNumber() + " has been dispatched. Tracking number "
            + order.trackingNumber() + ".");
  }
}
