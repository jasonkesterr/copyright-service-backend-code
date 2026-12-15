package com.copyrightsuk.copyright.transfer.api.dto.response;

import java.time.Instant;

public final class TransferResponses {
  private TransferResponses() {}

  public record Created(String transferId, String status, long feePence) {}

  public record Result(String transferId, String status) {}

  public record Accepted(String transferId, String status, String registrationId) {}

  public record Summary(
      String transferId,
      String registrationId,
      String transferType,
      String status,
      String toName,
      String toEmail,
      Instant createdAt,
      Instant completedAt) {}
}
