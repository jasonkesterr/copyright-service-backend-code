package com.copyrightsuk.copyright;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.copyrightsuk.copyright.account.domain.repository.IdentityProvider;
import com.copyrightsuk.copyright.duplicates.application.service.DuplicateService;
import com.copyrightsuk.copyright.evidence.EvidenceApi;
import com.copyrightsuk.copyright.evidence.domain.repository.*;
import com.copyrightsuk.copyright.orders.OrdersApi;
import com.copyrightsuk.copyright.orders.PaymentGateway;
import com.copyrightsuk.copyright.privacy.application.service.PrivacyService;
import com.copyrightsuk.copyright.shared.security.*;
import com.copyrightsuk.copyright.shared.utility.*;
import com.copyrightsuk.copyright.upload.StorageApi;
import com.copyrightsuk.copyright.upload.UploadApi;
import com.copyrightsuk.copyright.upload.domain.repository.MalwareScanner;
import java.io.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.*;
import tools.jackson.databind.*;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "server.address=127.0.0.1",
      "management.server.address=127.0.0.1",
      "management.server.port=0",
      "copyright.identity.audience=copyright-service"
    })
@ActiveProfiles("test")
@AutoConfigureMockMvc
@org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics
class CopyrightServiceApplicationTests {
  @MockitoBean TimestampAuthority tsa;
  @MockitoBean CertificateSigner signer;
  @MockitoBean StorageApi storage;
  @MockitoBean PaymentGateway payments;
  @MockitoBean IdentityProvider identity;
  @MockitoBean MalwareScanner scanner;

  private static LoopbackIssuer realm;

  @org.junit.jupiter.api.AfterAll
  static void closeRealm() {
    if (realm != null) realm.close();
  }

  @DynamicPropertySource
  static void settings(DynamicPropertyRegistry props) throws Exception {
    realm = new LoopbackIssuer();
    props.add("copyright.identity.issuer", realm::url);
    byte[] secret = new byte[32];
    new java.security.SecureRandom().nextBytes(secret);
    var key = java.util.Base64.getEncoder().encodeToString(secret);
    props.add("copyright.security.session-encryption-key", () -> key);
    props.add("copyright.stripe.webhook-secret", () -> key);
  }

  @Test
  void contextLoads() {
    for (String m : com.copyrightsuk.copyright.shared.database.ModuleDatabases.MODULES)
      assertTrue(
          db.queryForObject(
                  "select count(*) from " + m + ".flyway_schema_history where success",
                  Integer.class)
              >= 2);
  }

  @Autowired MockMvc mvc;
  JdbcTemplate db;

  @Autowired
  void testAdmin(org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails connection) {
    db =
        new JdbcTemplate(
            new org.springframework.jdbc.datasource.DriverManagerDataSource(
                connection.getJdbcUrl(), connection.getUsername(), connection.getPassword()));
  }

  @Autowired ObjectMapper json;
  @Autowired UploadApi uploads;
  @Autowired OrdersApi orders;
  @Autowired EvidenceApi evidence;
  @Autowired DuplicateService duplicates;
  @Autowired PrivacyService privacy;
  @Autowired DurableJobs jobs;
  @Autowired SecretCipher cipher;
  @Autowired org.springframework.core.env.Environment environment;
  String owner, other;
  static final String ROOT = "/api/v1";
  static final String ADDRESS =
      """
      {"line1":"17 Test Lane","city":"London","countryCode":"GB","postalCode":"SW1A 1AA"}
      """;
  static final String DRAFT =
      """
      {"title":"Original","category":"LITERARY","creationDate":"2025-03-20","authors":[{"fullName":"A. Writer","role":"author","country":"GB","isPrimaryClaimant":true}]}
      """;
  static final byte[] deposit = "Example work".getBytes(java.nio.charset.StandardCharsets.UTF_8);

  @BeforeEach
  void fixtures() {
    owner = UUID.randomUUID().toString();
    other = UUID.randomUUID().toString();
    when(storage.stagingBucket()).thenReturn("staging");
    when(storage.begin(anyString(), anyString())).thenReturn("multi");
    when(storage.sign(anyString(), anyString(), anyInt(), any()))
        .thenAnswer(
            i ->
                new StorageApi.SignedPart(
                    i.getArgument(2), "https://example.test/part", i.getArgument(3), Map.of()));
    when(storage.parts(anyString(), anyString()))
        .thenReturn(List.of(new StorageApi.Part(1, "part1")));
    when(storage.complete(anyString(), anyString(), anyList()))
        .thenAnswer(i -> new StorageApi.Stored("staging", i.getArgument(0), "v1", deposit.length));
    when(storage.read(anyString(), anyString(), anyString()))
        .thenAnswer(i -> new ByteArrayInputStream(deposit));
    when(storage.lock(anyString(), anyString(), anyString(), anyString(), any()))
        .thenAnswer(
            i -> new StorageApi.Stored("vault", i.getArgument(3), "locked", deposit.length));
    when(storage.putLocked(anyString(), any(), anyString(), any()))
        .thenAnswer(
            i ->
                new StorageApi.Stored(
                    "vault", i.getArgument(0), "locked", ((byte[]) i.getArgument(1)).length));
    when(storage.putTemporary(anyString(), any(), anyString()))
        .thenAnswer(
            i ->
                new StorageApi.Stored(
                    "staging", i.getArgument(0), "v2", ((byte[]) i.getArgument(1)).length));
    when(storage.signedGet(anyString(), anyString(), any()))
        .thenReturn("https://example.test/export");
    when(tsa.timestamp(any())).thenReturn(new byte[] {1, 2});
    when(signer.sign(any())).thenAnswer(i -> i.getArgument(0));
    when(payments.create(anyString(), anyString(), anyLong()))
        .thenAnswer(
            i ->
                new PaymentGateway.Intent(
                    "pi_" + i.getArgument(0),
                    "requires_payment_method",
                    i.getArgument(2),
                    "gbp",
                    i.getArgument(0),
                    i.getArgument(1),
                    "ephemeral",
                    false));
  }

  RequestPostProcessor as(String who, String role, boolean mfa) {
    return jwt()
        .jwt(
            j ->
                j.subject(who)
                    .claim("email", who + "@example.test")
                    .claim("name", "A. Writer")
                    .claim("email_verified", true)
                    .claim("sid", "session-" + who)
                    .claim("auth_time", Instant.now())
                    .claim("amr", mfa ? List.of("otp") : List.of("pwd"))
                    .expiresAt(Instant.now().plusSeconds(600)))
        .authorities(new SimpleGrantedAuthority("ROLE_" + role));
  }

  // The csrf() test helper changes the repository on the shared CsrfFilter. Keep
  // the application's CookieCsrfTokenRepository active for MockMvc and Tomcat.
  private RequestPostProcessor csrfCookie(boolean valid) {
    return request -> {
      String value = UUID.randomUUID().toString();
      request.setCookies(new jakarta.servlet.http.Cookie("XSRF-TOKEN", value));
      request.addHeader("X-XSRF-TOKEN", valid ? value : UUID.randomUUID().toString());
      return request;
    };
  }

  MockHttpServletRequestBuilder req(
      String method, String path, String who, String role, String body) {
    var builder =
        request(HttpMethod.valueOf(method), ROOT + path)
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .with(csrfCookie(true));
    if (who != null) builder.with(as(who, role, true));
    if (body != null) builder.contentType(MediaType.APPLICATION_JSON).content(body);
    return builder;
  }

  JsonNode check(MockHttpServletRequestBuilder request, int expected) throws Exception {
    var result = mvc.perform(request).andReturn();
    var r = result.getResponse();
    if (r.getStatus() != expected)
      fail(
          request
              + " "
              + result.getRequest().getRequestURI()
              + " expected "
              + expected
              + " but got "
              + r.getStatus()
              + " "
              + r.getContentAsString()
              + " "
              + result.getResolvedException(),
          result.getResolvedException());
    assertNotNull(r.getHeader("X-Request-ID"));
    if (r.getContentAsByteArray().length == 0) return json.createObjectNode();
    return json.readTree(r.getContentAsByteArray());
  }

  JsonNode call(String method, String path, String body, int status) throws Exception {
    return check(req(method, path, owner, "USER", body), status);
  }

  JsonNode getOk(String path) throws Exception {
    return call("GET", path, null, 200);
  }

  String field(JsonNode n, String f) {
    return n.get(f).asString();
  }

  JsonNode draft() throws Exception {
    return call("POST", "/registrations", DRAFT, 201);
  }

  String upload(String target, boolean transfer, boolean finish) throws Exception {
    String input =
        json.writeValueAsString(
            Map.of(
                "targetId",
                target,
                "targetType",
                transfer ? "TRANSFER_EVIDENCE" : "REGISTRATION_VERSION",
                "fileName",
                "document.txt",
                "mimeType",
                "text/plain",
                "byteSize",
                deposit.length,
                "clientSha256",
                Hashes.digest("SHA-256", deposit)));
    var init = call("POST", "/uploads/multipart/init", input, 201);
    assertEquals(1, init.get("parts").size());
    String id = field(init, "uploadId"), url = "/uploads/multipart/" + id;
    assertEquals("UPLOADING", field(getOk(url), "status"));
    call("POST", url + "/parts/refresh", "{\"partNumbers\":[2]}", 422);
    call("POST", url + "/parts/refresh", "{\"partNumbers\":[1]}", 200);
    if (finish) {
      call("POST", url + "/complete", "{\"etags\":[{\"partNumber\":1,\"etag\":\"wrong\"}]}", 422);
      call("POST", url + "/complete", "{\"etags\":[{\"partNumber\":1,\"etag\":\"part1\"}]}", 200);
      uploads.verifyStaged();
    }
    return id;
  }

  String line(String sku, String rid, String more) {
    return "{\"registrationId\":\""
        + rid
        + "\",\"itemType\":\""
        + sku
        + "\",\"quantity\":1"
        + more
        + "}";
  }

  String order(String lines, boolean ship) throws Exception {
    String items = "\"items\":[" + lines + "]";
    var q =
        call(
            "POST",
            "/checkout/quote",
            "{" + items + (ship ? ",\"shippingCountryCode\":\"GB\"" : "") + "}",
            200);
    var created =
        call(
            "POST",
            "/orders",
            "{"
                + items
                + ",\"quoteId\":\""
                + field(q, "quoteId")
                + "\",\"declarationAccepted\":true,\"declarationVersion\":\"local-v1\""
                + (ship ? ",\"shippingAddress\":" + ADDRESS : "")
                + "}",
            201);
    assertTrue(
        db.queryForObject(
                "select count(*) from checkout.quote_line where quote_id=?",
                Integer.class,
                field(q, "quoteId"))
            > 0);
    assertEquals(
        1,
        db.queryForObject(
            "select count(*) from orders.outbox_message where dedup_key=? and delivered_at is not"
                + " null",
            Integer.class,
            "prepare-payment:" + field(created, "orderId")));
    assertEquals(q.get("totalPence"), created.get("totalPence"));
    return field(created, "orderId");
  }

  void pay(String id) throws Exception {
    var order = getOk("/orders/" + id);
    long amount = order.get("totalPence").asLong();
    call("POST", "/orders/" + id + "/payment/retry", null, 200);
    var paid =
        new PaymentGateway.Intent("pi_" + id, "succeeded", amount, "gbp", id, owner, null, false);
    when(payments.retrieve("pi_" + id)).thenReturn(paid);
    orders.reconcile(id);
    orders.settle(paid);
    assertEquals(
        1,
        db.queryForObject(
            "select count(*) from payment.payment_attempt where intent_id=? and operation='SETTLE'",
            Integer.class,
            paid.id()));
    for (var i : orders.processing(id))
      switch (i.type()) {
        case "NEW_REGISTRATION", "REGISTRATION_UPDATE" -> evidence.seal(id, i.id());
        case "DUPLICATE_WORK_DIGITAL" -> duplicates.issue(id, i.id());
      }
  }

  String active() throws Exception {
    var d = draft();
    var rid = field(d, "id");
    var vid = field(d, "versionId");
    upload(vid, false, true);
    pay(
        order(
            line("NEW_REGISTRATION", rid, ",\"versionId\":\"" + vid + "\",\"termYears\":5"),
            false));
    assertEquals("ACTIVE", field(getOk("/registrations/" + rid), "status"));
    return rid;
  }

  @Test
  void draftsAreOwnedVersionedAndReplaySafe() throws Exception {
    var builder = req("POST", "/registrations", owner, "USER", DRAFT);
    var a = check(builder, 201);
    var again = check(builder, 201);
    assertEquals(a, again);
    check(builder.content(DRAFT.replace("Original", "Changed")), 409);
    String rid = field(a, "id"), vid = field(a, "versionId"), path = "/registrations/" + rid;
    check(req("GET", path, other, "USER", null), 404);
    assertEquals(
        1, getOk("/registrations?category=LITERARY&status=DRAFT&q=orig").get("items").size());
    call("GET", "/registrations?sort=ownerId", null, 400);
    call("GET", "/registrations?pageSize=101", null, 400);
    call("POST", "/registrations", DRAFT.replace("true", "false"), 422);
    call("POST", "/registrations", "{}", 400);
    var etag = field(getOk(path), "etag");
    check(
        req("PATCH", path, owner, "USER", "{\"title\":\"Edited\"}").header("If-Match", etag), 200);
    check(req("DELETE", path, owner, "USER", null).header("If-Match", etag), 409);
    var upload = upload(vid, false, true);
    String version = path + "/versions/" + vid;
    var response = mvc.perform(req("GET", version, owner, "USER", null)).andReturn().getResponse();
    assertEquals(
        "CLEAN", field(json.readTree(response.getContentAsString()).get("files").get(0), "status"));
    check(
        req("DELETE", version + "/files/" + upload, owner, "USER", null)
            .header("If-Match", response.getHeader("ETag")),
        204);
    check(
        req("DELETE", path, owner, "USER", null).header("If-Match", field(getOk(path), "etag")),
        204);
    assertEquals("CANCELLED", field(getOk(path), "status"));
  }

  @Test
  void fullDepositAndUpdate() throws Exception {
    var rid = active();
    String path = "/registrations/" + rid;
    var detail = getOk(path);
    var code = field(detail.get("certificates").get(0), "certificateCode");
    assertTrue(
        check(req("GET", "/public/verify/" + code, null, "USER", null), 200)
            .get("valid")
            .asBoolean());
    mvc.perform(req("GET", path + "/certificate", owner, "USER", null))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
    check(req("GET", path + "/certificate", other, "USER", null), 404);
    var update =
        call(
            "POST",
            path + "/updates",
            "{\"revisionNotes\":\"Second edition\",\"carryForwardPreviousFiles\":true}",
            201);
    var id =
        order(
            line(
                "REGISTRATION_UPDATE",
                rid,
                ",\"versionId\":\"" + field(update, "versionId") + "\""),
            false);
    pay(id);
    assertEquals(2, getOk(path).get("currentVersionNumber").asInt());
    assertEquals(detail.get("originalRegisteredAt"), getOk(path).get("originalRegisteredAt"));
    call("POST", path + "/renewals", "{\"extensionYears\":3}", 422);
    var renewal = call("POST", path + "/renewals", "{\"extensionYears\":10}", 200);
    pay(order(line("RENEWAL", rid, ",\"extensionYears\":10"), false));
    assertEquals(renewal.get("projectedExpiresAt"), getOk(path).get("expiresAt"));
    assertEquals(3, getOk("/orders").get("items").size());
    var receipt =
        mvc.perform(req("GET", "/orders/" + id + "/receipt", owner, "USER", null))
            .andReturn()
            .getResponse();
    assertEquals(200, receipt.getStatus());
    assertTrue(receipt.getContentAsString().startsWith("%PDF"));
  }

  @Test
  void duplicateEntitlementAndClaimLimit() throws Exception {
    String rid = active(), id = order(line("DUPLICATE_WORK_DIGITAL", rid, ""), false);
    pay(id);
    var grants = getOk("/orders/" + id + "/duplicate-grants").get("items");
    assertEquals(1, grants.size());
    String gid = field(grants.get(0), "grantId"),
        base = "/registrations/" + rid + "/duplicates/" + gid;
    call("GET", base + "/download", null, 409);
    check(req("POST", base + "/claim", other, "USER", null), 404);
    check(req("POST", base + "/claim", owner, "USER", null).with(as(owner, "USER", false)), 403);
    for (int n = 0; n < 2; n++) {
      call("POST", base + "/claim", null, 200);
      if (n == 0) call("POST", base + "/claim", null, 409);
      var result = mvc.perform(req("GET", base + "/download", owner, "USER", null)).andReturn();
      assertTrue(result.getRequest().isAsyncStarted());
      var zip = mvc.perform(asyncDispatch(result)).andReturn().getResponse();
      try (var in =
          new java.util.zip.ZipInputStream(new ByteArrayInputStream(zip.getContentAsByteArray()))) {
        assertNotNull(in.getNextEntry());
        assertArrayEquals(deposit, in.readAllBytes());
      }
      call("GET", base + "/download", null, 409);
    }
    call("POST", base + "/claim", null, 429);
  }

  @Test
  void transferRequiresPaidVerifiedRecipientAndKeepsPurchaserReceipt() throws Exception {
    String rid = active(), path = "/registrations/" + rid + "/transfers";
    String body =
        json.writeValueAsString(
            Map.of(
                "transferType",
                "STANDARD",
                "toName",
                "Recipient",
                "toEmail",
                other + "@example.test",
                "reason",
                "Assignment"));
    String id = field(call("POST", path, body, 201), "transferId"), url = "/transfers/" + id;
    call("POST", path, body, 409);
    check(req("POST", url + "/accept", other, "USER", "{}"), 409);
    call("POST", url + "/cancel", "{}", 200);
    id = field(call("POST", path, body, 201), "transferId");
    url = "/transfers/" + id;
    String oid = order(line("STANDARD_TRANSFER", rid, ",\"transferId\":\"" + id + "\""), false);
    pay(oid);
    assertEquals("PENDING_ACCEPTANCE", field(getOk(url), "status"));
    assertEquals(2, getOk("/transfers").get("items").size());
    call("POST", url + "/resend-invitation", null, 429);
    db.update(
        "update transfer.ownership_transfer set"
            + " revision=revision+1,last_invitation_at=now()-interval '10 minutes' where id=?",
        id);
    call("POST", url + "/resend-invitation", null, 202);
    check(
        req(
            "POST",
            url + "/accept",
            other,
            "USER",
            "{\"declarationAccepted\":true,\"acceptanceToken\":\"wrong\"}"),
        403);
    String encrypted =
        db.queryForObject(
            "select payload->>'encrypted' from operations.durable_job where dedup_key like ? order"
                + " by created_at desc limit 1",
            String.class,
            "transfer-invite:" + id + ":%");
    String token = field(json.readTree(cipher.decrypt(encrypted)), "text").split("&token=")[1];
    var request =
        json.writeValueAsString(Map.of("declarationAccepted", true, "acceptanceToken", token));
    check(req("POST", url + "/accept", other, "USER", request), 200);
    check(req("POST", url + "/accept", other, "USER", request), 409);
    call("GET", "/registrations/" + rid, null, 404);
    check(req("GET", "/registrations/" + rid, other, "USER", null), 200);
    assertEquals(
        200,
        mvc.perform(req("GET", "/orders/" + oid + "/receipt", owner, "USER", null))
            .andReturn()
            .getResponse()
            .getStatus());
    var former = getOk("/registrations?status=TRANSFERRED").get("items").get(0);
    assertEquals(rid, field(former, "id"));
    assertFalse(former.hasNonNull("latestCertificateUrl"));
    evidence.transferCertificate(other, rid, id);
  }

  @Test
  void inheritanceRequiresIndependentReview() throws Exception {
    String rid = active(), path = "/registrations/" + rid + "/transfers";
    var draft =
        call(
            "POST",
            "/transfer-evidence/drafts",
            json.writeValueAsString(Map.of("registrationId", rid)),
            201);
    var file = upload(field(draft, "evidenceDraftId"), true, true);
    String body =
        json.writeValueAsString(
            Map.of(
                "transferType",
                "INHERITANCE",
                "toName",
                "Recipient",
                "toEmail",
                other + "@example.test",
                "reason",
                "Inheritance",
                "supportingDocumentUploadId",
                file));
    var id = field(call("POST", path, body, 201), "transferId");
    String url = "/admin/transfers/" + id,
        verify = url + "/verify",
        admin = "reviewer",
        role = "COMPLIANCE_ADMIN";
    check(req("GET", "/admin/transfers", admin, role, null), 200);
    check(req("GET", url + "/evidence/wrong", admin, role, null), 404);
    assertEquals(
        200,
        mvc.perform(req("GET", url + "/evidence/" + file, admin, role, null))
            .andReturn()
            .getResponse()
            .getStatus());
    String decision = "{\"decision\":\"APPROVED\",\"complianceNotes\":\"Valid evidence\"}";
    check(req("POST", verify, owner, role, decision), 403);
    check(req("POST", verify, admin, role, decision.replace("APPROVED", "REJECTED")), 200);
    var second = field(call("POST", path, body, 201), "transferId");
    check(req("POST", "/admin/transfers/" + second + "/verify", admin, role, decision), 200);
    assertEquals("PENDING_ACCEPTANCE", field(getOk("/transfers/" + second), "status"));
  }

  @Test
  void profilePrivacyAndOperations() throws Exception {
    var profile = getOk("/account/profile");
    assertEquals(owner, field(profile, "accountId"));
    String etag =
        mvc.perform(req("GET", "/account/profile", owner, "USER", null))
            .andReturn()
            .getResponse()
            .getHeader("ETag");
    var updated =
        check(
            req(
                    "PATCH",
                    "/account/profile",
                    owner,
                    "USER",
                    "{\"name\":\"Alex\",\"organization\":\"Test\",\"phone\":\"012345678\",\"shippingAddress\":"
                        + ADDRESS
                        + ",\"billingAddress\":"
                        + ADDRESS
                        + "}")
                .header("If-Match", etag),
            200);
    assertEquals("Alex", field(updated, "name"));
    String base = "/account/privacy/exports",
        id = field(call("POST", base, null, 202), "requestId");
    call("POST", base, null, 409);
    check(req("GET", base + "/" + id, other, "USER", null), 404);
    assertEquals("QUEUED", field(getOk(base + "/" + id), "status"));
    privacy.export(id);
    assertEquals("READY", field(getOk(base + "/" + id), "status"));
    db.update("update privacy.privacy_request set expires_at=now() where id=?", id);
    call("GET", base + "/" + id, null, 410);
    call("POST", "/account/privacy/erasure-requests", "{\"reason\":\"close account\"}", 202);
    call("GET", "/admin/audit-events", null, 403);
    var events =
        check(
            req("GET", "/admin/audit-events?resourceId=" + id, "auditor", "AUDIT_ADMIN", null),
            200);
    assertTrue(events.get("items").size() >= 2);
    var job = jobs.enqueue("PROFILE_EXPORT", "manual-" + id, Map.of("requestId", id));
    String retry = "/admin/jobs/" + job + "/retry";
    check(req("POST", retry, "ops", "OPERATIONS_ADMIN", "{\"reason\":\"recovered\"}"), 409);
    db.update("update operations.durable_job set status='FAILED' where id=?", job);
    check(req("POST", retry, "ops", "OPERATIONS_ADMIN", "{\"reason\":\"recovered\"}"), 202);
  }

  @Test
  void adminDispatchAndReconciliation() throws Exception {
    String rid = active(),
        oid =
            order(
                line("PAPER_CERTIFICATE", rid, "") + "," + line("NOTICE_LABELS_SHEET", rid, ""),
                true);
    String fulfill = "/admin/orders/" + oid + "/fulfill",
        body = "{\"courier\":\"Mail\",\"trackingNumber\":\"GB123\"}";
    call("PATCH", fulfill, body, 403);
    pay(oid);
    var queue =
        mvc.perform(req("GET", "/admin/orders", "ops", "FULFILLMENT_OPS", null))
            .andReturn()
            .getResponse();
    assertEquals(200, queue.getStatus());
    var etag = json.readTree(queue.getHeader("X-Order-ETags")).get(oid).asText();
    assertFalse(queue.getContentAsString().contains("\"etag\""));
    check(
        req("PATCH", fulfill, "ops", "FULFILLMENT_OPS", body).header("If-Match", "\"outdated\""),
        409);
    var response =
        check(req("PATCH", fulfill, "ops", "FULFILLMENT_OPS", body).header("If-Match", etag), 200);
    assertEquals("DISPATCHED", field(response, "status"));
    assertTrue(
        db.queryForObject(
                "select count(*) from fulfillment.shipment s join fulfillment.shipment_item i on"
                    + " i.shipment_id=s.id where s.order_id=?",
                Integer.class,
                oid)
            > 0);
    assertEquals(
        1,
        db.queryForObject(
            "select count(*) from operations.durable_job where dedup_key=? and"
                + " job_type='DISPATCH_NOTIFICATION'",
            Integer.class,
            "order-dispatched:" + oid));
    check(
        req(
            "POST",
            "/admin/orders/" + oid + "/reconcile",
            "pay",
            "PAYMENT_ADMIN",
            "{\"reason\":\"Verify payment\"}"),
        202);
  }

  @Test
  void abortQuarantineAndCancellation() throws Exception {
    var d = draft();
    var rid = field(d, "id");
    var vid = field(d, "versionId");
    String id = upload(vid, false, false);
    check(
        req("DELETE", "/uploads/multipart/" + id, owner, "USER", null).header("If-Match", "\"0\""),
        204);
    assertEquals("ABORTED", field(getOk("/uploads/multipart/" + id), "status"));
    upload(vid, false, true);
    var oid =
        order(
            line("NEW_REGISTRATION", rid, ",\"versionId\":\"" + vid + "\",\"termYears\":5"), false);
    call("POST", "/orders/" + oid + "/cancel", "{}", 200);
    assertEquals("DRAFT", field(getOk("/registrations/" + rid), "status"));
    doThrow(com.copyrightsuk.copyright.shared.exception.ApiException.invalid("Detected"))
        .when(scanner)
        .check(any());
    String bad = upload(vid, false, true);
    assertEquals("QUARANTINED", field(getOk("/uploads/multipart/" + bad), "status"));
    assertEquals("QUARANTINED", field(getOk("/registrations/" + rid), "status"));
  }

  @Test
  void signedWebhookInboxDeduplicates() throws Exception {
    var d = draft();
    var rid = field(d, "id");
    var vid = field(d, "versionId");
    upload(vid, false, true);
    String oid =
        order(
            line("NEW_REGISTRATION", rid, ",\"versionId\":\"" + vid + "\",\"termYears\":10"),
            false);
    String event = "evt_" + UUID.randomUUID();
    long now = Instant.now().getEpochSecond();
    String body =
        json.writeValueAsString(
            Map.of(
                "id",
                event,
                "object",
                "event",
                "created",
                now,
                "type",
                "payment_intent.succeeded",
                "livemode",
                false,
                "data",
                Map.of(
                    "object",
                    Map.of(
                        "id",
                        "pi_" + oid,
                        "object",
                        "payment_intent",
                        "metadata",
                        Map.of("orderId", oid)))));
    var mac = javax.crypto.Mac.getInstance("HmacSHA256");
    mac.init(
        new javax.crypto.spec.SecretKeySpec(
            environment.getProperty("copyright.stripe.webhook-secret").getBytes(), "HmacSHA256"));
    String signature =
        "t=" + now + ",v1=" + HexFormat.of().formatHex(mac.doFinal((now + "." + body).getBytes()));
    for (int i = 0; i < 2; i++)
      check(
          req("POST", "/webhooks/payment", null, "", body).header("Stripe-Signature", signature),
          200);
    check(
        req("POST", "/webhooks/payment", null, "", body + " ")
            .header("Stripe-Signature", signature),
        400);
    assertEquals(
        1,
        db.queryForObject(
            "select count(*) from payment.payment_webhook_inbox where event_id=?",
            Integer.class,
            event));
    assertEquals(
        1,
        db.queryForObject(
            "select count(*) from operations.durable_job where dedup_key=?",
            Integer.class,
            "webhook:" + event));
  }

  @Test
  void accountSecurityAndIdpContract() throws Exception {
    var email = owner + "@example.test";
    String login =
        json.writeValueAsString(Map.of("email", email, "password", UUID.randomUUID().toString()));
    when(identity.register(any()))
        .thenReturn(
            new com.copyrightsuk.copyright.account.api.dto.response.AccountResponses.Registered(
                owner, "PENDING_VERIFICATION"));
    check(
        req(
            "POST",
            "/auth/register",
            null,
            "",
            login.replace("}", ",\"address\":" + ADDRESS + ",\"name\":\"Writer\"}")),
        201);
    check(req("POST", "/auth/login", null, "", "{}"), 400);
    when(identity.login(any()))
        .thenReturn(new IdentityProvider.IdentityResult("MFA_REQUIRED", "challenge", 120, null));
    assertEquals(
        "challenge", field(check(req("POST", "/auth/login", null, "", login), 200), "challengeId"));
    when(identity.verifyMfa(any()))
        .thenReturn(new IdentityProvider.IdentityResult("REJECTED", null, null, null));
    check(
        req(
            "POST",
            "/auth/mfa/verify",
            null,
            "",
            "{\"challengeId\":\"challenge\",\"otp\":\"123456\"}"),
        401);
    check(
        req("POST", "/auth/password-reset/request", null, "", "{\"email\":\"" + email + "\"}"),
        202);
    check(
        req(
            "POST",
            "/auth/password-reset/confirm",
            null,
            "",
            "{\"token\":\"one-time\",\"newPassword\":\"" + UUID.randomUUID() + "\"}"),
        204);
    check(req("POST", "/auth/verify-email", null, "", "{\"token\":\"one-time\"}"), 204);
    check(req("GET", "/auth/oidc/start?returnTo=//example.org", null, "", null), 400);
    check(req("GET", "/auth/oidc/start", null, "", null), 302);
    check(req("GET", "/auth/oidc/callback?code=test&state=bad", null, "", null), 400);
    check(req("GET", "/account/profile", null, "", null), 401);
    check(
        post(ROOT + "/registrations")
            .with(
                org.springframework.security.test.web.servlet.request
                    .SecurityMockMvcRequestPostProcessors.user("browser")
                    .roles("USER"))
            .with(csrfCookie(false))
            .contentType(MediaType.APPLICATION_JSON)
            .content(DRAFT),
        403);
    check(
        post(ROOT + "/registrations")
            .with(as(owner, "USER", true))
            .with(csrfCookie(true))
            .contentType(MediaType.APPLICATION_JSON)
            .content(DRAFT),
        400);
    check(
        req("PATCH", "/account/profile", owner, "USER", "{\"name\":\" \"}")
            .header("If-Match", "\"0\""),
        422);
    check(
        req("PATCH", "/account/profile", owner, "USER", "{\"name\":\"Name\"}")
            .header("If-Match", "\"0\""),
        200);
    check(req("POST", "/auth/session/refresh", null, "", null), 401);
  }

  @Test
  void invalidInputsEligibilityAndQuotas() throws Exception {
    var d = draft();
    String id = field(d, "id"), vid = field(d, "versionId"), base = "/registrations/" + id;
    for (var filter :
        List.of(
            "category=BAD",
            "status=FAKE",
            "page=0",
            "pageSize=0",
            "sort=title,other",
            "sort=title,a,b",
            "q=" + "a".repeat(501))) call("GET", "/registrations?" + filter, null, 400);
    call("GET", "/orders?status=INVALID", null, 400);
    call("GET", "/transfers?status=INVALID", null, 400);
    call("GET", "/public/verify/" + "a".repeat(101), null, 404);
    call("POST", "/registrations", DRAFT.replace("\"GB\"", "\"ZZ\""), 422);
    String currentTag = field(getOk(base), "etag");
    check(
        req("PATCH", base, owner, "USER", DRAFT.replace("Original", " "))
            .header("If-Match", currentTag),
        422);
    check(
        req(
                "PATCH",
                base,
                owner,
                "USER",
                DRAFT
                    .replace("Original", "Complete")
                    .replace("LITERARY", "OTHER")
                    .replace("\"category\"", "\"description\":\"Text\",\"category\""))
            .header("If-Match", currentTag),
        200);
    call(
        "POST",
        base + "/updates",
        "{\"revisionNotes\":\"changed\",\"carryForwardPreviousFiles\":false}",
        409);
    call("POST", base + "/renewals", "{\"extensionYears\":5}", 409);
    call("POST", "/transfer-evidence/drafts", "{\"registrationId\":\"" + id + "\"}", 409);
    call(
        "POST",
        base + "/transfers",
        "{\"transferType\":\"INHERITANCE\",\"toName\":\"Name\",\"toEmail\":\"some@example.test\",\"reason\":\"test\"}",
        422);
    call(
        "POST",
        base + "/transfers",
        "{\"transferType\":\"STANDARD\",\"toName\":\"Name\",\"toEmail\":\""
            + owner
            + "@example.test\",\"reason\":\"test\"}",
        422);
    String newItem = line("NEW_REGISTRATION", id, ",\"versionId\":\"" + vid + "\",\"termYears\":5");
    for (var sku :
        List.of(
            "NEW_REGISTRATION",
            "REGISTRATION_UPDATE",
            "RENEWAL",
            "PAPER_CERTIFICATE",
            "STANDARD_TRANSFER",
            "DUPLICATE_WORK_DIGITAL")) {
      var item = line(sku, id, "");
      call(
          "POST",
          "/checkout/quote",
          "{\"items\":[" + item + "]}",
          sku.equals("NEW_REGISTRATION") || sku.equals("RENEWAL") ? 422 : 409);
    }
    call("POST", "/checkout/quote", "{\"items\":[" + newItem + "]}", 409);
    call("POST", "/checkout/quote", "{\"items\":[" + newItem.replace(":5}", ":4}") + "]}", 422);
    call(
        "POST",
        "/checkout/quote",
        "{\"items\":[" + newItem.replace("quantity\":1", "quantity\":2") + "]}",
        422);
    call("POST", "/orders", "{\"items\":[" + newItem + "],\"declarationAccepted\":true}", 422);
    var input =
        json.writeValueAsString(
            Map.of(
                "targetId",
                vid,
                "targetType",
                "REGISTRATION_VERSION",
                "fileName",
                "work.txt",
                "mimeType",
                "text/plain",
                "byteSize",
                12,
                "clientSha256",
                Hashes.digest("SHA-256", deposit)));
    for (var bad : List.of("../work", "x\\file", "x/y", "bad\nname"))
      call(
          "POST",
          "/uploads/multipart/init",
          input.replace("\"work.txt\"", json.writeValueAsString(bad)),
          422);
    call(
        "POST",
        "/uploads/multipart/init",
        input.replace("text/plain", "application/x-invalid"),
        422);
    call(
        "POST",
        "/uploads/multipart/init",
        input.replace("byteSize\":12", "byteSize\":104857601"),
        413);
    String uid = upload(vid, false, false), url = "/uploads/multipart/" + uid;
    check(req("GET", url, other, "USER", null), 404);
    call("POST", url + "/parts/refresh", "{\"partNumbers\":[1,1]}", 422);
    call("POST", url + "/complete", "{\"etags\":[{\"partNumber\":2,\"etag\":\"x\"}]}", 422);
    call(
        "POST",
        url + "/complete",
        "{\"etags\":[{\"partNumber\":1,\"etag\":\"x\"},{\"partNumber\":2,\"etag\":\"x\"}]}",
        422);
    db.update("update upload.upload_session set expires_at=now() where id=?", uid);
    call("GET", url, null, 410);
    call("POST", url + "/parts/refresh", "{\"partNumbers\":[1]}", 410);
    uploads.reconcileExpired();
    call("GET", "/registrations/" + id + "/certificate", null, 409);
    upload(vid, false, true);
    String oid = order(newItem, false), path = "/orders/" + oid;
    call("POST", "/checkout/quote", "{\"items\":[" + newItem + "]}", 409);
    call("GET", path + "/receipt", null, 409);
    check(req("GET", path, other, "USER", null), 404);
    check(
        req("DELETE", base, owner, "USER", null).header("If-Match", field(getOk(base), "etag")),
        409);
    orders.preparePayment(oid);
    long total = getOk(path).get("totalPence").asLong();
    for (String state : List.of("succeeded", "processing", "requires_payment_method")) {
      var intent =
          new PaymentGateway.Intent("pi_" + oid, state, total, "gbp", oid, owner, null, false);
      when(payments.retrieve("pi_" + oid)).thenReturn(intent);
      when(payments.cancel(anyString(), anyString()))
          .thenReturn(
              new PaymentGateway.Intent(
                  "pi_" + oid, "canceled", total, "gbp", oid, owner, null, false));
      call("POST", path + "/cancel", "{}", state.startsWith("requires") ? 200 : 409);
    }
    call("POST", path + "/cancel", "{}", 409);
  }

  @Test
  void raceCreatesOneDraft() throws Exception {
    var key = UUID.randomUUID().toString();
    try (var pool = java.util.concurrent.Executors.newFixedThreadPool(4)) {
      List<java.util.concurrent.Callable<String>> tasks = new ArrayList<>();
      for (int n = 0; n < 4; n++)
        tasks.add(
            () ->
                field(
                    check(
                        post(ROOT + "/registrations")
                            .with(csrfCookie(true))
                            .with(as(owner, "USER", true))
                            .header("Idempotency-Key", key)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(DRAFT),
                        201),
                    "id"));
      var ids = new HashSet<String>();
      for (var result : pool.invokeAll(tasks)) ids.add(result.get());
      assertEquals(1, ids.size());
      assertEquals(1, getOk("/registrations").get("items").size());
    }
  }

  private int port(String property) {
    return environment.getRequiredProperty(property, Integer.class);
  }

  @Test
  void browserSessionSurvivesProfileDraftAndRefresh() throws Exception {
    var email = owner + "@example.test";
    var signIn = Map.of("email", email, "password", UUID.randomUUID().toString());
    var profile = "/api/v1/account/profile";
    var initial =
        new IdentityProvider.Tokens(
            realm.token(owner, "USER"), UUID.randomUUID().toString(), null, 600);
    var rotated =
        new IdentityProvider.Tokens(
            realm.token(owner, "USER"), UUID.randomUUID().toString(), null, 600);
    when(identity.register(any()))
        .thenReturn(
            new com.copyrightsuk.copyright.account.api.dto.response.AccountResponses.Registered(
                owner, "PENDING_VERIFICATION"));
    when(identity.login(any()))
        .thenReturn(new IdentityProvider.IdentityResult("AUTHENTICATED", null, null, initial));
    when(identity.refresh(initial.refreshToken())).thenReturn(rotated);

    try (var client = new BrowserClient(port("local.server.port"))) {
      var body = json.createObjectNode();
      signIn.forEach(body::put);
      body.put("name", "Local Author");
      body.set("address", json.readTree(ADDRESS));
      client.post("/auth/register", body.toString(), UUID.randomUUID().toString(), false, 201);
      var login =
          client.post(
              "/auth/login",
              json.writeValueAsString(signIn),
              UUID.randomUUID().toString(),
              false,
              200);
      assertEquals("AUTHENTICATED", json.readTree(login).path("status").asString());
      var originalSession = client.cookie("SESSION");
      var account = json.readTree(client.get(profile, null, 200));
      assertEquals(owner, account.path("accountId").asString());
      assertEquals("London", account.path("shippingAddress").path("city").asString());
      client.cookie("XSRF-TOKEN");
      client.post("/registrations", DRAFT, UUID.randomUUID().toString(), false, 403);
      var key = UUID.randomUUID().toString();
      var created = json.readTree(client.post("/registrations", DRAFT, key, true, 201));
      assertTrue(created.hasNonNull("id"));
      assertEquals(created, json.readTree(client.post("/registrations", DRAFT, key, true, 201)));
      var refresh = "/auth/session/refresh";
      var refreshKey = UUID.randomUUID().toString();
      var response = client.post(refresh, "{}", refreshKey, true, 200);
      assertFalse(originalSession.equals(client.cookie("SESSION")), "Session ID must rotate");
      assertEquals(response, client.post(refresh, "{}", refreshKey, true, 200));
      verify(identity, times(1)).refresh(initial.refreshToken());
      assertEquals(account, json.readTree(client.get(profile, null, 200)));
      client.post("/auth/logout", "{}", UUID.randomUUID().toString(), true, 204);
      verify(identity).logout(rotated.refreshToken());
      client.get(profile, null, 401);
    }
  }

  @Test
  void managementListenerRequiresMonitoringRole() throws Exception {
    int management = port("local.management.port");
    int api = port("local.server.port");
    assertNotEquals(api, management);
    var user = realm.token(owner, "USER");
    var monitor = realm.token(other, "MONITORING");
    try (var client = new BrowserClient(management);
        var publicClient = new BrowserClient(api)) {
      for (String suffix : List.of("health/liveness", "health/readiness", "prometheus")) {
        String path = "/actuator/" + suffix;
        client.get(path, null, 401);
        client.get(path, user, 403);
        String result = client.get(path, monitor, 200);
        if (suffix.equals("prometheus")) assertTrue(result.contains("# TYPE "));
        else assertEquals("UP", json.readTree(result).path("status").asString());
      }
      publicClient.get("/api/v1/account/profile", monitor, 403);
    }
  }

  @Test
  void mvcRoutesMatchOpenApiAndProtectedOperationsRejectAnonymousClients(
      @Autowired
          @org.springframework.beans.factory.annotation.Qualifier("requestMappingHandlerMapping")
          org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping
              handlers)
      throws Exception {
    var actual = new TreeSet<String>();
    for (var info : handlers.getHandlerMethods().keySet()) {
      for (var path : info.getPatternValues()) {
        if (!path.startsWith(ROOT + "/")) continue;
        for (var method : info.getMethodsCondition().getMethods()) actual.add(method + " " + path);
      }
    }
    var expected = new TreeSet<String>();
    try (var client = new BrowserClient(port("local.server.port"));
        var stream = getClass().getResourceAsStream("/static/openapi.json")) {
      client.get(ROOT + "/account/profile", null, 401);
      for (var route : json.readTree(stream).path("paths").properties()) {
        String path = route.getKey();
        if (!path.startsWith(ROOT + "/")) continue;
        for (var operation : route.getValue().properties()) {
          var method = operation.getKey().toUpperCase(Locale.ROOT);
          expected.add(method + " " + path);
          var security = operation.getValue().path("security");
          if (security.isEmpty() || security.path(0).has("StripeSignature")) continue;
          var response = client.denied(method, path.replaceAll("[{][^}]+[}]", owner));
          assertEquals(
              "UNAUTHENTICATED", json.readTree(response).path("error").path("code").asString());
        }
      }
    }
    assertEquals(57, expected.size());
    assertEquals(expected, actual);
  }
}
