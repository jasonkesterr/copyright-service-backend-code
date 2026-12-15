package com.copyrightsuk.copyright;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModulesTest {
  @Test
  void noCyclesOrInternalDependencies() {
    ApplicationModules.of(CopyrightServiceApplication.class).verify();
  }
}
