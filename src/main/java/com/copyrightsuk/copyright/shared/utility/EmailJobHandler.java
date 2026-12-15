package com.copyrightsuk.copyright.shared.utility;

import com.copyrightsuk.copyright.shared.security.SecretCipher;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class EmailJobHandler implements JobHandler {
  private final NotificationSender sender;
  private final SecretCipher cipher;
  private final ObjectMapper json;

  public EmailJobHandler(NotificationSender sender, SecretCipher cipher, ObjectMapper json) {
    this.sender = sender;
    this.cipher = cipher;
    this.json = json;
  }

  public String type() {
    return "SEND_EMAIL";
  }

  public void handle(String id, JsonNode payload) {
    var message = json.readTree(cipher.decrypt(payload.path("encrypted").asText()));
    sender.send(
        message.path("to").asText(),
        message.path("subject").asText(),
        message.path("text").asText());
  }
}
