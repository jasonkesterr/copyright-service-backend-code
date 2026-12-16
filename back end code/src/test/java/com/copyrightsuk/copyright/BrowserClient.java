package com.copyrightsuk.copyright;

import static org.junit.jupiter.api.Assertions.*;

import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.UUID;

/** Real cookie jar and HTTP requests, without Spring Security test request overrides. */
final class BrowserClient implements AutoCloseable {
  private final CookieManager cookies = new CookieManager();
  private final HttpClient client = HttpClient.newBuilder()
      .proxy(HttpClient.Builder.NO_PROXY).cookieHandler(cookies)
      .version(HttpClient.Version.HTTP_1_1).build();
  private final String base;

  BrowserClient(int port) {
    base = "http://127.0.0.1:" + port;
  }

  String cookie(String name) {
    return cookies.getCookieStore().getCookies().stream()
        .filter(c -> c.getName().equals(name) && !c.hasExpired() && !c.getValue().isBlank())
        .findFirst().orElseThrow(() -> new AssertionError("Missing " + name)).getValue();
  }

  String get(String path, String bearer, int expected) throws Exception {
    var builder = HttpRequest.newBuilder(URI.create(base + path));
    if (bearer != null) builder.header("Authorization", "Bearer " + bearer);
    return send(builder.GET(), expected);
  }

  String post(String path, String body, String key, boolean csrf, int expected) throws Exception {
    var builder = HttpRequest.newBuilder(URI.create(base + "/api/v1" + path))
        .header("Content-Type", "application/json")
        .header("Idempotency-Key", key)
        .POST(HttpRequest.BodyPublishers.ofString(body));
    if (csrf) builder.header("X-XSRF-TOKEN", cookie("XSRF-TOKEN"));
    return send(builder, expected);
  }

  String denied(String method, String path) throws Exception {
    var builder = HttpRequest.newBuilder(URI.create(base + path))
        .method(method, HttpRequest.BodyPublishers.noBody())
        .header("Idempotency-Key", UUID.randomUUID().toString());
    if (!method.equals("GET")) builder.header("X-XSRF-TOKEN", cookie("XSRF-TOKEN"));
    return send(builder, 401);
  }

  private String send(HttpRequest.Builder builder, int expected) throws Exception {
    var request = builder.timeout(Duration.ofSeconds(60)).build();
    var response = client.send(request, HttpResponse.BodyHandlers.ofString());
    assertEquals(expected, response.statusCode(), request.method() + " " + request.uri().getPath());
    return response.body();
  }

  public void close() {
    client.close();
  }
}
