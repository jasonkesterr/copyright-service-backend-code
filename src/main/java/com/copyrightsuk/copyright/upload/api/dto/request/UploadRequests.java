package com.copyrightsuk.copyright.upload.api.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;

public final class UploadRequests {
  private UploadRequests() {}

  public enum TargetType {
    REGISTRATION_VERSION,
    TRANSFER_EVIDENCE
  }

  public record Init(
      @NotNull TargetType targetType,
      @NotBlank @Size(max = 100) String targetId,
      @NotBlank @Size(max = 255) String fileName,
      @NotBlank @Size(max = 150) String mimeType,
      @Positive long byteSize,
      @NotBlank @Pattern(regexp = "[a-f0-9]{64}") String clientSha256) {}

  public record ETag(@Min(1) @Max(10000) int partNumber, @NotBlank @Size(max = 200) String etag) {}

  public record Complete(@NotEmpty @Size(max = 10000) List<@NotNull @Valid ETag> etags) {}

  public record Refresh(
      @NotEmpty @Size(max = 10000) List<@Min(1) @Max(10000) Integer> partNumbers) {}
}
