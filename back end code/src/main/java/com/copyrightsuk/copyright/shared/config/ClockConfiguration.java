package com.copyrightsuk.copyright.shared.config;

import org.springframework.context.annotation.*;

@Configuration
public class ClockConfiguration {
  @Bean
  java.time.Clock clock() {
    return java.time.Clock.systemUTC();
  }
}
