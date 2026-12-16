package com.copyrightsuk.copyright.shared.security;

import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.crypto.Cipher;
import javax.crypto.spec.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class SecretCipher {
  private final SecretKeySpec key;

  public SecretCipher(@Value("${copyright.security.session-encryption-key}") String value) {
    byte[] bytes = Base64.getDecoder().decode(value);
    if (bytes.length != 32)
      throw new IllegalArgumentException("Session encryption key must be 32 bytes");
    this.key = new SecretKeySpec(bytes, "AES");
  }

  public String encrypt(String text) {
    try {
      byte[] iv = new byte[12];
      new java.security.SecureRandom().nextBytes(iv);
      var c = Cipher.getInstance("AES/GCM/NoPadding");
      c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));
      byte[] data = c.doFinal(text.getBytes(StandardCharsets.UTF_8));
      byte[] result = new byte[iv.length + data.length];
      System.arraycopy(iv, 0, result, 0, iv.length);
      System.arraycopy(data, 0, result, iv.length, data.length);
      return Base64.getEncoder().encodeToString(result);
    } catch (java.security.GeneralSecurityException e) {
      throw new IllegalStateException("Session encryption failed", e);
    }
  }

  public String decrypt(String text) {
    try {
      byte[] data = Base64.getDecoder().decode(text);
      if (data.length < 28) throw new IllegalArgumentException();
      var c = Cipher.getInstance("AES/GCM/NoPadding");
      c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, Arrays.copyOf(data, 12)));
      return new String(
          c.doFinal(Arrays.copyOfRange(data, 12, data.length)), StandardCharsets.UTF_8);
    } catch (java.security.GeneralSecurityException | IllegalArgumentException e) {
      throw new com.copyrightsuk.copyright.shared.exception.ApiException(
          401, "SESSION_INVALID", "Sign in again");
    }
  }
}
