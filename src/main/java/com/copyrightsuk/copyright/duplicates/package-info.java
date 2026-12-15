@org.springframework.modulith.ApplicationModule(
    allowedDependencies = {
      "shared",
      "registration",
      "upload",
      "orders",
      "evidence",
      "audit",
      "registration::dto",
      "upload::dto",
      "orders::dto",
      "evidence::dto"
    })
package com.copyrightsuk.copyright.duplicates;
