package com.copyrightsuk.copyright.evidence;

import java.time.Instant;

public interface EvidenceApi {
  byte[] certificate(String owner, String registrationId, Integer versionNumber);

  Verification verify(String code);

  void seal(String orderId, String itemId);

  void transferCertificate(String owner, String registrationId, String transferId);

  record Verification(
      boolean valid,
      String referenceNumber,
      String ownerName,
      Instant registeredAt,
      String manifestSha256,
      String status) {}
}
