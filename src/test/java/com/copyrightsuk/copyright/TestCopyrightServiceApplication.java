package com.copyrightsuk.copyright;

import org.springframework.boot.SpringApplication;

public class TestCopyrightServiceApplication {

  public static void main(String[] args) {
    SpringApplication.from(CopyrightServiceApplication::main)
        .with(TestcontainersConfiguration.class)
        .run(args);
  }
}
