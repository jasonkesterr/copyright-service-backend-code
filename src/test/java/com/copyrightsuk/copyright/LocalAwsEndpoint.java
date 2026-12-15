package com.copyrightsuk.copyright;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Only for the JSON POST operations used by the KMS and SES adapters. */
public final class LocalAwsEndpoint implements AutoCloseable {
  private static final Pattern SIGNATURE = Pattern.compile(
      "AWS4-HMAC-SHA256 Credential=([^/]+)/([0-9]{8})/eu-west-2/([a-z0-9]+)/aws4_request,"
          + "\\s*SignedHeaders=([a-z0-9;-]+),\\s*Signature=([a-f0-9]{64})");
  private final ObjectMapper json = new ObjectMapper();
  private final AtomicReference<Throwable> failure = new AtomicReference<>();
  private final AwsBasicCredentials identity = AwsBasicCredentials.create(
      UUID.randomUUID().toString().replace("-", "").substring(0, 20), UUID.randomUUID().toString());
  private final HttpServer server;

  public record Reply(int status, Object body) {}

  @FunctionalInterface
  public interface Operation {
    Reply respond(Headers headers, JsonNode request) throws Exception;
  }

  public LocalAwsEndpoint(String service, String path, Operation operation) throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/", exchange -> {
      try (exchange) {
        Reply reply;
        try {
          assertEquals("POST", exchange.getRequestMethod());
          assertEquals(path, exchange.getRequestURI().toASCIIString());
          byte[] body = exchange.getRequestBody().readNBytes(65537);
          assertTrue(body.length <= 65536);
          verifySignature(exchange, service, path, body);
          reply = operation.respond(exchange.getRequestHeaders(), json.readTree(body));
        } catch (Throwable error) {
          failure.compareAndSet(null, error);
          exchange.sendResponseHeaders(400, -1);
          return;
        }
        byte[] bytes = json.writeValueAsBytes(reply.body());
        exchange.getResponseHeaders().set("Content-Type",
            service.equals("kms") ? "application/x-amz-json-1.1" : "application/json");
        exchange.sendResponseHeaders(reply.status(), bytes.length);
        exchange.getResponseBody().write(bytes);
      }
    });
    server.start();
  }

  public URI uri() {
    return URI.create("http://127.0.0.1:" + server.getAddress().getPort());
  }

  public StaticCredentialsProvider credentials() {
    return StaticCredentialsProvider.create(identity);
  }

  private static byte[] hmac(byte[] key, String input) throws Exception {
    var mac = Mac.getInstance("HmacSHA256");
    mac.init(new SecretKeySpec(key, "HmacSHA256"));
    return mac.doFinal(input.getBytes(UTF_8));
  }

  private static String sha256(byte[] bytes) throws Exception {
    return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
  }

  private void verifySignature(HttpExchange exchange, String service, String path, byte[] body)
      throws Exception {
    var headers = exchange.getRequestHeaders();
    var signature = SIGNATURE.matcher(headers.getFirst("Authorization"));
    assertTrue(signature.matches(), "Expected AWS Signature Version 4");
    assertTrue(identity.accessKeyId().equals(signature.group(1)), "Unexpected SDK credentials");
    String date = signature.group(2);
    assertEquals(service, signature.group(3));
    String signed = signature.group(4);
    var canonicalHeaders = new StringBuilder();
    for (String name : signed.split(";")) {
      var values = headers.get(name);
      assertNotNull(values, "Missing signed header");
      canonicalHeaders.append(name).append(':')
          .append(String.join(",", values).trim().replaceAll("\\s+", " ")).append('\n');
    }
    String canonical = "POST\n" + path + "\n\n" + canonicalHeaders + "\n" + signed + "\n" + sha256(body);
    String scope = date + "/eu-west-2/" + service + "/aws4_request";
    String toSign = "AWS4-HMAC-SHA256\n" + headers.getFirst("X-Amz-Date") + "\n"
        + scope + "\n" + sha256(canonical.getBytes(UTF_8));
    byte[] key = ("AWS4" + identity.secretAccessKey()).getBytes(UTF_8);
    for (String element : scope.split("/")) key = hmac(key, element);
    assertTrue(MessageDigest.isEqual(hmac(key, toSign), HexFormat.of().parseHex(signature.group(5))),
        "Request signature mismatch");
  }

  @Override
  public void close() {
    server.stop(0);
    if (failure.get() != null) throw new AssertionError("Local AWS request failed", failure.get());
  }
}
