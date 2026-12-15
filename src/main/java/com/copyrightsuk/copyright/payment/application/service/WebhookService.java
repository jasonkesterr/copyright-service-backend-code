package com.copyrightsuk.copyright.payment.application.service;

import com.copyrightsuk.copyright.shared.exception.ApiException;
import com.copyrightsuk.copyright.shared.utility.DurableJobs;
import com.stripe.net.Webhook;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
public class WebhookService {
  private final JdbcTemplate jdbc;
  private final DurableJobs jobs;
  private final ObjectMapper json;
  private final String secret, account;
  private final boolean live;

  public WebhookService(
      @org.springframework.beans.factory.annotation.Qualifier("paymentJdbc") JdbcTemplate jdbc,
      DurableJobs jobs,
      ObjectMapper json,
      @Value("${copyright.stripe.webhook-secret}") String secret,
      @Value("${copyright.stripe.account:}") String account,
      @Value("${copyright.stripe.live:false}") boolean live) {
    this.jdbc = jdbc;
    this.jobs = jobs;
    this.json = json;
    this.secret = secret;
    this.account = account;
    this.live = live;
  }

  @Transactional
  public void accept(byte[] bytes, String signature) {
    if (bytes.length > 1048576 || signature == null)
      throw new ApiException(400, "INVALID_WEBHOOK", "Invalid webhook");
    String raw = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
    if (!java.util.Arrays.equals(bytes, raw.getBytes(java.nio.charset.StandardCharsets.UTF_8)))
      throw new ApiException(400, "INVALID_WEBHOOK", "Invalid encoding");
    com.stripe.model.Event event;
    try {
      event = Webhook.constructEvent(raw, signature, secret, 300);
    } catch (com.stripe.exception.SignatureVerificationException | RuntimeException e) {
      throw new ApiException(400, "INVALID_WEBHOOK", "Invalid webhook signature or body");
    }
    if (event.getType() == null
        || event.getType().length() > 100
        || event.getLivemode() == null
        || event.getId() == null
        || event.getId().length() > 200
        || Boolean.TRUE.equals(event.getLivemode()) != live
        || !Objects.equals(account.isBlank() ? null : account, event.getAccount()))
      throw new ApiException(
          400, "INVALID_WEBHOOK_ACCOUNT", "Unexpected webhook account or environment");
    var body = json.readTree(raw);
    String intent = body.path("data").path("object").path("id").asText();
    String order = body.path("data").path("object").path("metadata").path("orderId").asText();
    int inserted =
        jdbc.update(
            "insert into"
                + " payment.payment_webhook_inbox(event_id,event_type,intent_id,order_id,received_at,status)"
                + " values (?,?,?,?,current_timestamp,?) on conflict do nothing",
            event.getId(),
            event.getType(),
            intent,
            order,
            "RECEIVED");
    if (inserted == 0) return;
    if (event.getType().startsWith("payment_intent.") && !order.isBlank() && order.length() <= 100)
      jobs.enqueue(
          "PAYMENT_WEBHOOK",
          "webhook:" + event.getId(),
          Map.of("eventId", event.getId(), "orderId", order, "intentId", intent));
    else
      jdbc.update(
          "update payment.payment_webhook_inbox set status='IGNORED' where event_id=?",
          event.getId());
  }
}
