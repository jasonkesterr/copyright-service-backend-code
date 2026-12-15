package com.copyrightsuk.copyright.privacy.application.service;

import com.copyrightsuk.copyright.shared.utility.JobHandler;

@org.springframework.stereotype.Component
public record PrivacyJobs(PrivacyService service) implements JobHandler {
  public String type() {
    return "PROFILE_EXPORT";
  }

  public void handle(String id, tools.jackson.databind.JsonNode payload) {
    service.export(payload.get("requestId").asString());
  }
}
