package com.copyrightsuk.copyright;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@org.springframework.boot.context.properties.ConfigurationPropertiesScan
@org.springframework.scheduling.annotation.EnableScheduling
@SpringBootApplication
public class CopyrightServiceApplication {

  public static void main(String[] args) {
    SpringApplication.run(CopyrightServiceApplication.class, args);
  }
}
