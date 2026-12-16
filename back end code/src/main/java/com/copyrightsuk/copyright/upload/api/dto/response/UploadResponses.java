package com.copyrightsuk.copyright.upload.api.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class UploadResponses {
  private UploadResponses() {}

  public record PartURL(
      int partNumber,
      String presignedUrl,
      Instant expiresAt,
      Map<String, String> requiredHeaders) {}

  public record PartETag(int partNumber, String etag) {}

  public record Initialized(String uploadId, long partSizeBytes, List<PartURL> parts) {}

  public record Completed(String workFileId, String status) {}

  public record Status(
      String uploadId, String status, List<PartETag> completedParts, Instant expiresAt) {}

  public record Refreshed(List<PartURL> parts) {}
}
