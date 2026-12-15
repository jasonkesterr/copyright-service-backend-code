package com.copyrightsuk.copyright.shared.utility;

import tools.jackson.databind.JsonNode;

public interface JobHandler {
  String type();

  void handle(String jobId, JsonNode payload);
}
