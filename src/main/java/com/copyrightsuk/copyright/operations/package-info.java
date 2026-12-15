@org.springframework.modulith.ApplicationModule(
    allowedDependencies = {
      "shared",
      "audit",
      "payment",
      "evidence",
      "upload",
      "privacy",
      "payment::dto",
      "evidence::dto",
      "upload::dto",
      "privacy::dto"
    })
package com.copyrightsuk.copyright.operations;
