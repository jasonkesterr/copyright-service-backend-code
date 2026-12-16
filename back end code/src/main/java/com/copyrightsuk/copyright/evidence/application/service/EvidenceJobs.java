package com.copyrightsuk.copyright.evidence.application.service;

import com.copyrightsuk.copyright.evidence.EvidenceApi;
import com.copyrightsuk.copyright.shared.utility.JobHandler;
import org.springframework.context.annotation.*;
import tools.jackson.databind.JsonNode;

@Configuration
public class EvidenceJobs {
  @Bean
  JobHandler sealVersion(EvidenceApi evidence) {
    return new JobHandler() {
      public String type() {
        return "SEAL_VERSION";
      }

      public void handle(String id, JsonNode p) {
        evidence.seal(p.path("orderId").asText(), p.path("itemId").asText());
      }
    };
  }

  @Bean
  JobHandler transferCertificate(EvidenceApi evidence) {
    return new JobHandler() {
      public String type() {
        return "TRANSFER_CERTIFICATE";
      }

      public void handle(String id, JsonNode p) {
        evidence.transferCertificate(
            p.path("ownerId").asText(),
            p.path("registrationId").asText(),
            p.path("transferId").asText());
      }
    };
  }
}
