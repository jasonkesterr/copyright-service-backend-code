package com.copyrightsuk.copyright.shared.config;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.copyrightsuk.copyright.LocalAwsEndpoint;
import com.copyrightsuk.copyright.LocalAwsEndpoint.Reply;
import com.copyrightsuk.copyright.account.AccountApi;
import com.copyrightsuk.copyright.account.api.dto.response.AccountResponses.Profile;
import com.copyrightsuk.copyright.fulfillment.application.service.DispatchNotification;
import com.copyrightsuk.copyright.operations.application.service.JobDispatcher;
import com.copyrightsuk.copyright.orders.OrdersApi;
import com.copyrightsuk.copyright.orders.api.dto.response.OrderResponses.Detail;
import com.copyrightsuk.copyright.shared.exception.ApiException;
import com.copyrightsuk.copyright.shared.security.SecretCipher;
import com.copyrightsuk.copyright.shared.utility.*;
import com.copyrightsuk.copyright.upload.UploadApi;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sesv2.*;
import software.amazon.awssdk.services.sesv2.model.SesV2Exception;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class SesDeliveryTest {
  private static final String FROM = "service@example.test";
  private static final String TO = "author@example.test";
  private static final String BOUNCE = "reject@example.test";
  private final ObjectMapper json = new ObjectMapper();

  private JsonNode payload(SecretCipher cipher, String to) {
    String body = json.writeValueAsString(Map.of(
        "to", to, "subject", "Transfer – résumé", "text", "Copyright © 2026\nConfirm ownership."));
    return json.createObjectNode().put("encrypted", cipher.encrypt(body));
  }

  @Test
  void sendsUtf8AndDispatchNotificationsAndPropagatesRejections() throws Exception {
    var inbox = new CopyOnWriteArrayList<JsonNode>();
    try (var endpoint = new LocalAwsEndpoint("ses", "/v2/email/outbound-emails", (headers, message) -> {
      assertEquals(FROM, message.path("FromEmailAddress").asString());
      var destination = message.path("Destination");
      assertEquals(1, destination.path("ToAddresses").size());
      assertTrue(destination.path("CcAddresses").isEmpty());
      assertTrue(destination.path("BccAddresses").isEmpty());
      var to = destination.path("ToAddresses").path(0).asString();
      var simple = message.path("Content").path("Simple");
      assertEquals("UTF-8", simple.path("Subject").path("Charset").asString());
      assertEquals("UTF-8", simple.path("Body").path("Text").path("Charset").asString());
      if (BOUNCE.equals(to))
        return new Reply(400, Map.of("__type", "MessageRejected", "message", "Local rejection"));
      assertEquals(TO, to);
      inbox.add(simple);
      return new Reply(200, Map.of("MessageId", UUID.randomUUID().toString()));
    });
        var client = SesV2Client.builder().region(Region.EU_WEST_2)
            .endpointOverride(endpoint.uri()).credentialsProvider(endpoint.credentials()).build();
        var factory = mockStatic(SesV2Client.class)) {
      var builder = mock(SesV2ClientBuilder.class, RETURNS_SELF);
      when(builder.build()).thenReturn(client);
      factory.when(SesV2Client::builder).thenReturn(builder);
      var sender = new NotificationConfiguration().ses(FROM, "eu-west-2");
      var key = new byte[32];
      new SecureRandom().nextBytes(key);
      var cipher = new SecretCipher(Base64.getEncoder().encodeToString(key));
      var handler = new EmailJobHandler(sender, cipher, json);
      handler.handle("notification", payload(cipher, TO));
      assertEquals(1, inbox.size());
      assertEquals("Transfer – résumé", inbox.getFirst().path("Subject").path("Data").asString());
      assertEquals("Copyright © 2026\nConfirm ownership.",
          inbox.getFirst().path("Body").path("Text").path("Data").asString());
      assertThrows(ApiException.class, () ->
          handler.handle("broken", json.createObjectNode().put("encrypted", "invalid")));

      var jobs = mock(DurableJobs.class);
      var job = new DurableJobs.Job("rejected", handler.type(), payload(cipher, BOUNCE), 1, "lease");
      when(jobs.claim()).thenReturn(Optional.of(job));
      new JobDispatcher(List.of(handler), jobs, mock(UploadApi.class)).dispatch();
      verify(jobs).fail(eq(job), isA(SesV2Exception.class));
      verify(jobs, never()).complete(any());
      assertEquals(1, inbox.size());

      var accounts = mock(AccountApi.class);
      var orders = mock(OrdersApi.class);
      var detail = mock(Detail.class);
      when(orders.detail("owner", "order")).thenReturn(detail);
      when(detail.orderNumber()).thenReturn("TEST-1");
      when(detail.trackingNumber()).thenReturn("TRACK-1");
      var dispatch = new DispatchNotification(accounts, orders, sender);
      var event = json.createObjectNode().put("ownerId", "owner").put("orderId", "order");
      when(accounts.internalProfile("owner")).thenReturn(profile(false), profile(true));
      assertThrows(IllegalStateException.class, () -> dispatch.handle("unverified", event));
      assertEquals(1, inbox.size());
      dispatch.handle("verified", event);
      assertEquals(2, inbox.size());
      assertEquals("Order TEST-1 has been dispatched. Tracking number TRACK-1.",
          inbox.getLast().path("Body").path("Text").path("Data").asString());
    }
  }

  private Profile profile(boolean verified) {
    return new Profile("owner", TO, verified, "Author", null, null, null, null);
  }
}
