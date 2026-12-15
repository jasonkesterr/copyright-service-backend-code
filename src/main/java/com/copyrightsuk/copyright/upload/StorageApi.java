package com.copyrightsuk.copyright.upload;

import java.io.InputStream;
import java.time.Instant;
import java.util.List;

public interface StorageApi {
  String begin(String key, String mime);

  SignedPart sign(String key, String uploadId, int part, Instant expiry);

  List<Part> parts(String key, String uploadId);

  Stored complete(String key, String uploadId, List<Part> parts);

  void abort(String key, String uploadId);

  InputStream read(String bucket, String key, String version);

  Stored lock(
      String sourceBucket, String sourceKey, String sourceVersion, String key, Instant retainUntil);

  void extendRetention(String bucket, String key, String version, Instant until);

  Stored putLocked(String key, byte[] content, String mime, Instant retainUntil);

  Stored putTemporary(String key, byte[] content, String mime);

  String signedGet(String key, String version, Instant expiresAt);

  String stagingBucket();

  record Part(int partNumber, String etag) {}

  record SignedPart(
      int partNumber,
      String presignedUrl,
      Instant expiresAt,
      java.util.Map<String, String> requiredHeaders) {}

  record Stored(String bucket, String key, String versionId, long size) {}
}
