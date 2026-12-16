package com.copyrightsuk.copyright.duplicates.application.service;

import com.copyrightsuk.copyright.shared.utility.JobHandler;

@org.springframework.stereotype.Component
public record DuplicateJob(DuplicateService service) implements JobHandler {
  public String type() {
    return "CREATE_DUPLICATE_GRANT";
  }

  public void handle(String id, tools.jackson.databind.JsonNode payload) {
    service.issue(payload.get("orderId").asString(), payload.get("itemId").asString());
  }
}
