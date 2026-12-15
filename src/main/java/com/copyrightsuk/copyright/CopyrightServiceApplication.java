package com.copyrightsuk.copyright;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@org.springframework.boot.context.properties.ConfigurationPropertiesScan
@org.springframework.scheduling.annotation.EnableScheduling
@SpringBootApplication
public class CopyrightServiceApplication {

  public static void main(String[] args) throws Exception {
    String mode = System.getenv().getOrDefault("COPYRIGHT_RUNTIME", "gateway");
    if (mode.equals("audit")) {
      com.copyrightsuk.copyright.audit.AuditNode.serve();
      return;
    }
    if (!mode.equals("gateway")) throw new IllegalArgumentException("Unknown runtime");
    SpringApplication.run(CopyrightServiceApplication.class, args);
  }
}
