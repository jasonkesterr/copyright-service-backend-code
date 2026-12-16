package com.copyrightsuk.copyright.payment.infrastructure.adapter;

import com.copyrightsuk.copyright.orders.PaymentGateway;
import com.copyrightsuk.copyright.shared.exception.ApiException;
import com.stripe.StripeClient;
import com.stripe.model.PaymentIntent;
import com.stripe.net.RequestOptions;
import com.stripe.param.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class StripeGateway implements PaymentGateway {
  private final StripeClient client;
  private final String account;
  private final boolean live;

  public StripeGateway(
      @Value("${copyright.stripe.secret-key}") String key,
      @Value("${copyright.stripe.api-base:https://api.stripe.com}") String base,
      @Value("${copyright.stripe.account:}") String account,
      @Value("${copyright.stripe.live:false}") boolean live) {
    this.client =
        StripeClient.builder()
            .setApiKey(key)
            .setApiBase(base)
            .setConnectTimeout(5000)
            .setReadTimeout(15000)
            .setMaxNetworkRetries(2)
            .build();
    this.account = account;
    this.live = live;
  }

  private RequestOptions options(String key) {
    var b = RequestOptions.builder();
    if (key != null) b.setIdempotencyKey(key);
    if (!account.isBlank()) b.setStripeAccount(account);
    return b.build();
  }

  private Intent map(PaymentIntent p) {
    if (Boolean.TRUE.equals(p.getLivemode()) != live)
      throw ApiException.conflict("Payment environment mismatch");
    return new Intent(
        p.getId(),
        p.getStatus(),
        p.getAmount(),
        p.getCurrency(),
        p.getMetadata().get("orderId"),
        p.getMetadata().get("ownerId"),
        p.getClientSecret(),
        p.getLivemode());
  }

  @Override
  public Intent create(String order, String owner, long amount) {
    try {
      return map(
          client
              .v1()
              .paymentIntents()
              .create(
                  PaymentIntentCreateParams.builder()
                      .setAmount(amount)
                      .setCurrency("gbp")
                      .putMetadata("orderId", order)
                      .putMetadata("ownerId", owner)
                      .setAutomaticPaymentMethods(
                          PaymentIntentCreateParams.AutomaticPaymentMethods.builder()
                              .setEnabled(true)
                              .build())
                      .build(),
                  options("order:" + order)));
    } catch (com.stripe.exception.StripeException e) {
      throw ApiException.unavailable();
    }
  }

  @Override
  public Intent retrieve(String id) {
    try {
      return map(client.v1().paymentIntents().retrieve(id, options(null)));
    } catch (com.stripe.exception.StripeException e) {
      throw ApiException.unavailable();
    }
  }

  @Override
  public Intent cancel(String id, String key) {
    try {
      return map(
          client
              .v1()
              .paymentIntents()
              .cancel(id, PaymentIntentCancelParams.builder().build(), options(key)));
    } catch (com.stripe.exception.InvalidRequestException e) {
      throw ApiException.conflict("Payment cannot be cancelled in its current state");
    } catch (com.stripe.exception.StripeException e) {
      throw ApiException.unavailable();
    }
  }

  @Override
  public String refund(String id, long amount, String key) {
    try {
      var refund =
          client
              .v1()
              .refunds()
              .create(
                  RefundCreateParams.builder().setPaymentIntent(id).setAmount(amount).build(),
                  options(key));
      if (!"succeeded".equals(refund.getStatus())) throw ApiException.unavailable();
      return refund.getId();
    } catch (com.stripe.exception.StripeException e) {
      throw ApiException.unavailable();
    }
  }
}
