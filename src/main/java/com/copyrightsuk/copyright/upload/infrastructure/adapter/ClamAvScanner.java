package com.copyrightsuk.copyright.upload.infrastructure.adapter;

import com.copyrightsuk.copyright.shared.exception.ApiException;
import com.copyrightsuk.copyright.upload.domain.repository.MalwareScanner;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class ClamAvScanner implements MalwareScanner {
  private final String host;
  private final int port;

  public ClamAvScanner(
      @Value("${copyright.antivirus.host}") String host,
      @Value("${copyright.antivirus.port}") int port) {
    this.host = host;
    this.port = port;
  }

  @Override
  public void check(Path file) {
    try (var socket = new Socket()) {
      socket.connect(new InetSocketAddress(host, port), 5000);
      socket.setSoTimeout(120000);
      var output = new DataOutputStream(socket.getOutputStream());
      output.write("zINSTREAM\0".getBytes(StandardCharsets.US_ASCII));
      try (var input = Files.newInputStream(file)) {
        byte[] buffer = new byte[65536];
        int n;
        while ((n = input.read(buffer)) != -1) {
          output.writeInt(n);
          output.write(buffer, 0, n);
        }
      }
      output.writeInt(0);
      output.flush();
      var response = new ByteArrayOutputStream();
      int c;
      while ((c = socket.getInputStream().read()) != -1 && c != 0 && response.size() < 4096)
        response.write(c);
      String result = response.toString(StandardCharsets.US_ASCII);
      if (result.endsWith(" FOUND"))
        throw new ApiException(422, "MALWARE_DETECTED", "Deposit failed malware screening");
      if (!result.equals("stream: OK")) throw ApiException.unavailable();
    } catch (IOException e) {
      throw ApiException.unavailable();
    }
  }
}
