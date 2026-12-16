package com.copyrightsuk.copyright.upload.infrastructure.adapter;

import com.copyrightsuk.copyright.shared.exception.ApiException;
import com.copyrightsuk.copyright.upload.StorageApi;
import java.io.InputStream;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.*;

@Component
public class S3StorageAdapter implements StorageApi {
  private final S3Client s3;
  private final S3Presigner signer;
  private final String staging, vault, kms;
  private final Clock clock;

  public S3StorageAdapter(
      S3Client s3,
      S3Presigner signer,
      @Value("${copyright.storage.staging-bucket}") String staging,
      @Value("${copyright.storage.vault-bucket}") String vault,
      @Value("${copyright.storage.kms-key:}") String kms,
      Clock clock) {
    this.s3 = s3;
    this.signer = signer;
    this.staging = staging;
    this.vault = vault;
    this.kms = kms;
    this.clock = clock;
  }

  @Override
  public String stagingBucket() {
    return staging;
  }

  private <T> T provider(java.util.function.Supplier<T> action) {
    try {
      return action.get();
    } catch (software.amazon.awssdk.core.exception.SdkException e) {
      throw ApiException.unavailable();
    }
  }

  @Override
  public String begin(String key, String mime) {
    return provider(
        () ->
            s3.createMultipartUpload(b -> b.bucket(staging).key(key).contentType(mime)).uploadId());
  }

  @Override
  public SignedPart sign(String key, String upload, int part, Instant expiry) {
    return provider(
        () -> {
          var signed =
              signer.presignUploadPart(
                  b ->
                      b.signatureDuration(Duration.between(clock.instant(), expiry))
                          .uploadPartRequest(
                              p -> p.bucket(staging).key(key).uploadId(upload).partNumber(part)));
          var headers = new HashMap<String, String>();
          signed
              .signedHeaders()
              .forEach(
                  (k, v) -> {
                    if (!k.equalsIgnoreCase("host")) headers.put(k, String.join(",", v));
                  });
          return new SignedPart(part, signed.url().toString(), expiry, headers);
        });
  }

  @Override
  public List<StorageApi.Part> parts(String key, String upload) {
    return provider(
        () -> {
          var result = new ArrayList<StorageApi.Part>();
          for (var page : s3.listPartsPaginator(b -> b.bucket(staging).key(key).uploadId(upload)))
            for (var part : page.parts())
              result.add(new StorageApi.Part(part.partNumber(), part.eTag()));
          return result;
        });
  }

  @Override
  public Stored complete(String key, String upload, List<StorageApi.Part> parts) {
    return provider(
        () -> {
          var complete =
              s3.completeMultipartUpload(
                  b ->
                      b.bucket(staging)
                          .key(key)
                          .uploadId(upload)
                          .multipartUpload(
                              c ->
                                  c.parts(
                                      parts.stream()
                                          .map(
                                              p ->
                                                  CompletedPart.builder()
                                                      .partNumber(p.partNumber())
                                                      .eTag(p.etag())
                                                      .build())
                                          .toList())));
          if (complete.versionId() == null)
            throw new IllegalStateException("Versioning is required on staging bucket");
          var head = s3.headObject(b -> b.bucket(staging).key(key).versionId(complete.versionId()));
          return new Stored(staging, key, complete.versionId(), head.contentLength());
        });
  }

  @Override
  public void abort(String key, String upload) {
    provider(() -> s3.abortMultipartUpload(b -> b.bucket(staging).key(key).uploadId(upload)));
  }

  @Override
  public InputStream read(String bucket, String key, String version) {
    if (version == null) throw ApiException.conflict("A pinned object version is required");
    return provider(() -> s3.getObject(b -> b.bucket(bucket).key(key).versionId(version)));
  }

  private void verifyRetention(String key, String version, Instant until) {
    if (version == null) throw new IllegalStateException("Missing immutable version");
    var retention =
        s3.getObjectRetention(b -> b.bucket(vault).key(key).versionId(version)).retention();
    if (retention == null
        || retention.mode() != ObjectLockRetentionMode.COMPLIANCE
        || retention.retainUntilDate().isBefore(until))
      throw new IllegalStateException("Vault retention verification failed");
  }

  @Override
  public void extendRetention(String bucket, String key, String version, Instant until) {
    if (!vault.equals(bucket) || version == null)
      throw ApiException.conflict("A pinned vault version is required");
    provider(
        () -> {
          var current =
              s3.getObjectRetention(b -> b.bucket(vault).key(key).versionId(version)).retention();
          if (current == null || current.mode() != ObjectLockRetentionMode.COMPLIANCE)
            throw ApiException.conflict("Evidence is not locked");
          if (current.retainUntilDate().isBefore(until)) {
            s3.putObjectRetention(
                b ->
                    b.bucket(vault)
                        .key(key)
                        .versionId(version)
                        .retention(
                            r ->
                                r.mode(ObjectLockRetentionMode.COMPLIANCE)
                                    .retainUntilDate(until.plusSeconds(1))));
            verifyRetention(key, version, until);
          }
          return true;
        });
  }

  @Override
  public Stored lock(
      String bucket, String key, String version, String destination, Instant retention) {
    return provider(
        () -> {
          var b =
              CopyObjectRequest.builder()
                  .sourceBucket(bucket)
                  .sourceKey(key)
                  .sourceVersionId(version)
                  .destinationBucket(vault)
                  .destinationKey(destination)
                  .objectLockMode(ObjectLockMode.COMPLIANCE)
                  .objectLockRetainUntilDate(retention.plusSeconds(1));
          if (!kms.isBlank()) b.serverSideEncryption(ServerSideEncryption.AWS_KMS).ssekmsKeyId(kms);
          var copy = s3.copyObject(b.build());
          verifyRetention(destination, copy.versionId(), retention);
          var head =
              s3.headObject(h -> h.bucket(vault).key(destination).versionId(copy.versionId()));
          return new Stored(vault, destination, copy.versionId(), head.contentLength());
        });
  }

  @Override
  public Stored putLocked(String key, byte[] content, String mime, Instant retention) {
    return provider(
        () -> {
          var b =
              PutObjectRequest.builder()
                  .bucket(vault)
                  .key(key)
                  .contentType(mime)
                  .objectLockMode(ObjectLockMode.COMPLIANCE)
                  .objectLockRetainUntilDate(retention.plusSeconds(1));
          if (!kms.isBlank()) b.serverSideEncryption(ServerSideEncryption.AWS_KMS).ssekmsKeyId(kms);
          var result = s3.putObject(b.build(), RequestBody.fromBytes(content));
          verifyRetention(key, result.versionId(), retention);
          return new Stored(vault, key, result.versionId(), content.length);
        });
  }

  @Override
  public Stored putTemporary(String key, byte[] content, String mime) {
    return provider(
        () -> {
          var result =
              s3.putObject(
                  b -> b.bucket(staging).key(key).contentType(mime),
                  RequestBody.fromBytes(content));
          return new Stored(staging, key, result.versionId(), content.length);
        });
  }

  @Override
  public String signedGet(String key, String version, Instant expiresAt) {
    return provider(
        () ->
            signer
                .presignGetObject(
                    b ->
                        b.signatureDuration(Duration.between(clock.instant(), expiresAt))
                            .getObjectRequest(
                                r ->
                                    r.bucket(staging)
                                        .key(key)
                                        .versionId(version)
                                        .responseContentDisposition("attachment")
                                        .responseCacheControl("no-store")))
                .url()
                .toString());
  }
}
