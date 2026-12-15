package com.copyrightsuk.copyright.shared.utility;

import jakarta.persistence.*;
import java.time.Instant;

@MappedSuperclass
public abstract class VersionedEntity {
  @Id protected String id = java.util.UUID.randomUUID().toString();
  @Version protected Long revision;

  @Column(nullable = false, updatable = false)
  protected Instant createdAt = Instant.now();

  public String id() {
    return id;
  }

  public long revision() {
    return revision == null ? 0 : revision;
  }

  public Instant createdAt() {
    return createdAt;
  }

  public String etag() {
    return "\"" + revision() + "\"";
  }

  public void match(String etag) {
    if (etag == null || !etag.equals(etag()))
      throw new com.copyrightsuk.copyright.shared.exception.ApiException(
          409, "VERSION_CONFLICT", "Supply the current resource ETag in If-Match");
  }
}
