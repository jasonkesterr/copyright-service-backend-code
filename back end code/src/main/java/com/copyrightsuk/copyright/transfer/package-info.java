@org.springframework.modulith.ApplicationModule(
    allowedDependencies = {
      "shared",
      "account",
      "registration",
      "upload",
      "audit",
      "account::dto",
      "registration::dto",
      "upload::dto"
    })
package com.copyrightsuk.copyright.transfer;
