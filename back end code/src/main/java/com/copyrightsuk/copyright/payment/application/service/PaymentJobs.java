package com.copyrightsuk.copyright.payment.application.service;

import com.copyrightsuk.copyright.orders.*;
import com.copyrightsuk.copyright.shared.exception.ApiException;
import com.copyrightsuk.copyright.shared.utility.JobHandler;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;

@Configuration
public class PaymentJobs {
  private record Handler(String type, java.util.function.Consumer<JsonNode> action)
      implements JobHandler {
    public void handle(String jobId, JsonNode payload) {
      action.accept(payload);
    }
  }

  @Bean
  JobHandler preparePayment(OrdersApi orders) {
    return new Handler("PREPARE_PAYMENT", p -> orders.preparePayment(p.path("orderId").asText()));
  }

  @Bean
  JobHandler reconcilePayment(OrdersApi orders) {
    return new Handler("RECONCILE_PAYMENT", p -> orders.reconcile(p.path("orderId").asText()));
  }

  @Bean
  JobHandler webhookPayment(
      OrdersApi orders,
      PaymentGateway gateway,
      @org.springframework.beans.factory.annotation.Qualifier("paymentJdbc") JdbcTemplate jdbc) {
    return new Handler(
        "PAYMENT_WEBHOOK",
        p -> {
          var intent = gateway.retrieve(p.path("intentId").asText());
          if (!p.path("orderId").asText().equals(intent.orderId()))
            throw ApiException.conflict("Webhook payment ownership mismatch");
          orders.settle(intent);
          jdbc.update(
              "update payment.payment_webhook_inbox set"
                  + " status='PROCESSED',processed_at=current_timestamp where event_id=?",
              p.path("eventId").asText());
        });
  }

  @Bean
  JobHandler refundTransfer(OrdersApi orders) {
    return new Handler(
        "REFUND_TRANSFER",
        p -> orders.refundTransfer(p.path("orderId").asText(), p.path("transferId").asText()));
  }
}
