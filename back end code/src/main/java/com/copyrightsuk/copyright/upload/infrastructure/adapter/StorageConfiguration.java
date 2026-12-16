package com.copyrightsuk.copyright.upload.infrastructure.adapter;

import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.*;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Configuration
public class StorageConfiguration {
  @Bean
  S3Client s3(
      @Value("${copyright.storage.region}") String region,
      @Value("${copyright.storage.endpoint:}") String endpoint) {
    var b =
        S3Client.builder()
            .region(Region.of(region))
            .serviceConfiguration(
                S3Configuration.builder().pathStyleAccessEnabled(!endpoint.isBlank()).build());
    if (!endpoint.isBlank()) b.endpointOverride(URI.create(endpoint));
    return b.build();
  }

  @Bean
  S3Presigner presigner(
      @Value("${copyright.storage.region}") String region,
      @Value("${copyright.storage.endpoint:}") String endpoint) {
    var b =
        S3Presigner.builder()
            .region(Region.of(region))
            .serviceConfiguration(
                S3Configuration.builder().pathStyleAccessEnabled(!endpoint.isBlank()).build());
    if (!endpoint.isBlank()) b.endpointOverride(URI.create(endpoint));
    return b.build();
  }
}
