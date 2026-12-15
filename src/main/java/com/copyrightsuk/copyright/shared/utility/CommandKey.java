package com.copyrightsuk.copyright.shared.utility;

import com.copyrightsuk.copyright.shared.exception.ApiException;
import java.util.UUID;

public final class CommandKey {
  private CommandKey() {}

  public static String require(String key) {
    try {
      if (key == null || !UUID.fromString(key).toString().equalsIgnoreCase(key))
        throw new IllegalArgumentException();
    } catch (IllegalArgumentException e) {
      throw new ApiException(400, "IDEMPOTENCY_KEY_REQUIRED", "Supply a UUID Idempotency-Key");
    }
    return key;
  }
}
