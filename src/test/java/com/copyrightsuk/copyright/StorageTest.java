package com.copyrightsuk.copyright;

import static org.junit.jupiter.api.Assertions.*;

import com.copyrightsuk.copyright.shared.exception.ApiException;
import com.copyrightsuk.copyright.upload.infrastructure.adapter.S3StorageAdapter;
import com.github.dockerjava.api.model.ExposedPort;
import com.github.dockerjava.api.model.PortBinding;
import com.github.dockerjava.api.model.Ports;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import software.amazon.awssdk.auth.credentials.*;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.*;
import software.amazon.awssdk.services.s3.model.*;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

class StorageTest {
  @Test
  void multipartAndLockedVersions() throws Exception {
    var access = UUID.randomUUID().toString().replace("-", "").substring(0, 20);
    var secret = UUID.randomUUID().toString();
    try (var storage =
        new GenericContainer<>(
                "rustfs/rustfs@sha256:69bd3c4d8d79b74723bfd68c9fbd9085155d4d4b44a5a136d87502f3075cc68c")
            .withEnv("RUSTFS_ACCESS_KEY", access)
            .withEnv("RUSTFS_SECRET_KEY", secret)
            .withEnv("RUSTFS_REGION", "eu-west-2")
            .withEnv("RUSTFS_VOLUMES", "/data")
            .withExposedPorts(9000)
            .withCreateContainerCmdModifier(cmd -> cmd.getHostConfig()
                .withPortBindings(new PortBinding(
                    Ports.Binding.bindIpAndPort("127.0.0.1", 0), ExposedPort.tcp(9000)))
                .withCpuPeriod(100000L).withCpuQuota(10000L))) {
      storage.start();
      var endpoint = URI.create("http://127.0.0.1:" + storage.getMappedPort(9000));
      var credentials =
          StaticCredentialsProvider.create(AwsBasicCredentials.create(access, secret));
      var config = S3Configuration.builder().pathStyleAccessEnabled(true).build();
      try (var s3 =
              S3Client.builder()
                  .endpointOverride(endpoint)
                  .region(Region.EU_WEST_2)
                  .credentialsProvider(credentials)
                  .serviceConfiguration(config)
                  .build();
          var signer =
              S3Presigner.builder()
                  .endpointOverride(endpoint)
                  .region(Region.EU_WEST_2)
                  .credentialsProvider(credentials)
                  .serviceConfiguration(config)
                  .build();
          var http = HttpClient.newBuilder().proxy(HttpClient.Builder.NO_PROXY).build()) {
        s3.createBucket(
            b ->
                b.bucket("staging")
                    .createBucketConfiguration(c -> c.locationConstraint("eu-west-2")));
        s3.putBucketVersioning(
            b ->
                b.bucket("staging")
                    .versioningConfiguration(v -> v.status(BucketVersioningStatus.ENABLED)));
        s3.createBucket(
            b ->
                b.bucket("vault")
                    .objectLockEnabledForBucket(true)
                    .createBucketConfiguration(c -> c.locationConstraint("eu-west-2")));
        var api = new S3StorageAdapter(s3, signer, "staging", "vault", "", Clock.systemUTC());
        var until = Instant.now().plusSeconds(600);
        var id = api.begin("work", "text/plain");
        var part = api.sign("work", id, 1, until);
        var request =
            HttpRequest.newBuilder(URI.create(part.presignedUrl()))
                .PUT(HttpRequest.BodyPublishers.ofString("evidence"));
        part.requiredHeaders().forEach(request::header);
        var res = http.send(request.build(), HttpResponse.BodyHandlers.discarding());
        assertEquals(200, res.statusCode());
        var parts = api.parts("work", id);
        assertEquals(res.headers().firstValue("ETag").orElseThrow(), parts.getFirst().etag());
        var stored = api.complete("work", id, parts);
        assertEquals(8, stored.size());
        // Replacing a staging key must not change which bytes the order seals.
        var newer = api.putTemporary("work", "later bytes".getBytes(), "text/plain");
        assertNotEquals(stored.versionId(), newer.versionId());
        var copy = api.lock(api.stagingBucket(), "work", stored.versionId(), "protected", until);
        assertEquals(8, copy.size());
        var initial = retention(s3, copy.versionId());
        assertEquals(ObjectLockRetentionMode.COMPLIANCE, initial.mode());
        api.extendRetention("vault", "protected", copy.versionId(), until.minusSeconds(90));
        assertEquals(initial.retainUntilDate(), retention(s3, copy.versionId()).retainUntilDate());
        api.extendRetention("vault", "protected", copy.versionId(), until.plusSeconds(300));
        assertFalse(retention(s3, copy.versionId()).retainUntilDate().isBefore(until.plusSeconds(300)));
        var denial = assertThrows(S3Exception.class, () -> s3.deleteObject(
            b -> b.bucket("vault").key("protected").versionId(copy.versionId())));
        assertEquals(403, denial.statusCode(), "Deleting the locked test version must fail");
        assertThrows(
            ApiException.class,
            () -> api.extendRetention("staging", "protected", copy.versionId(), until));
        try (var stream = api.read("vault", "protected", copy.versionId())) {
          assertEquals("evidence", new String(stream.readAllBytes()));
        }
        assertThrows(ApiException.class, () -> api.read("vault", "protected", null));
        var document =
            api.putLocked("document", "certificate".getBytes(), "application/pdf", until);
        assertNotNull(document.versionId());
        var export = api.putTemporary("export", "data".getBytes(), "application/json");
        api.putTemporary("export", "replacement".getBytes(), "application/json");
        var signed = api.signedGet("export", export.versionId(), until);
        assertEquals(
            "data",
            http.send(
                    HttpRequest.newBuilder(URI.create(signed)).GET().build(),
                    HttpResponse.BodyHandlers.ofString())
                .body());
        var abandoned = api.begin("aborted", "text/plain");
        api.abort("aborted", abandoned);
        assertTrue(s3.listMultipartUploads(b -> b.bucket("staging")).uploads().isEmpty());
      }
    }
  }

  private record VaultWrite(
      String method, String path, String algorithm, String key, String mode, String until,
      String copySource) {}

  @Test
  void encryptedVaultWritesFailClosedWhenAccessDenied() throws Exception {
    var sent = new CopyOnWriteArrayList<VaultWrite>();
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/", exchange -> {
      try (exchange) {
        var headers = exchange.getRequestHeaders();
        sent.add(new VaultWrite(exchange.getRequestMethod(), exchange.getRequestURI().getPath(),
            headers.getFirst("X-Amz-Server-Side-Encryption"),
            headers.getFirst("X-Amz-Server-Side-Encryption-Aws-Kms-Key-Id"),
            headers.getFirst("X-Amz-Object-Lock-Mode"),
            headers.getFirst("X-Amz-Object-Lock-Retain-Until-Date"),
            headers.getFirst("X-Amz-Copy-Source")));
        exchange.getRequestBody().readAllBytes();
        byte[] denied = "<Error><Code>AccessDenied</Code><Message>Denied</Message></Error>"
            .getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/xml");
        exchange.sendResponseHeaders(403, denied.length);
        exchange.getResponseBody().write(denied);
      }
    });
    server.start();
    var credentials = StaticCredentialsProvider.create(AwsBasicCredentials.create(
        UUID.randomUUID().toString(), UUID.randomUUID().toString()));
    var endpoint = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
    try (var s3 = S3Client.builder().region(Region.EU_WEST_2).endpointOverride(endpoint)
            .credentialsProvider(credentials).forcePathStyle(true).build();
        var signer = S3Presigner.builder().region(Region.EU_WEST_2)
            .credentialsProvider(credentials).endpointOverride(endpoint).build()) {
      var key = "alias/local-vault";
      var api = new S3StorageAdapter(s3, signer, "staging", "vault", key, Clock.systemUTC());
      var until = Instant.now().plusSeconds(600);
      assertEquals(503, assertThrows(ApiException.class,
          () -> api.lock("staging", "work", "pinned", "protected", until)).status());
      assertEquals(503, assertThrows(ApiException.class,
          () -> api.putLocked("manifest", new byte[] {1, 2}, "application/json", until)).status());
      assertEquals(2, sent.size(), "Unexpected fallback request after access denial");
      assertEquals("/vault/protected", sent.getFirst().path());
      assertTrue(sent.getFirst().copySource().endsWith("staging/work?versionId=pinned"));
      assertEquals("/vault/manifest", sent.getLast().path());
      for (var write : sent) {
        assertEquals("PUT", write.method());
        assertEquals("aws:kms", write.algorithm());
        assertEquals(key, write.key());
        assertEquals("COMPLIANCE", write.mode());
        assertFalse(Instant.parse(write.until()).isBefore(until));
      }
    } finally {
      server.stop(0);
    }
  }

  private static ObjectLockRetention retention(S3Client s3, String version) {
    return s3.getObjectRetention(b -> b.bucket("vault").key("protected").versionId(version))
        .retention();
  }
}
