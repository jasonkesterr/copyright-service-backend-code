@org.springframework.modulith.ApplicationModule(
    allowedDependencies = {
      "shared",
      "account",
      "account::dto",
      "checkout",
      "registration",
      "upload",
      "transfer",
      "audit",
      "checkout::dto",
      "registration::dto",
      "upload::dto",
      "transfer::dto"
    })
package com.copyrightsuk.copyright.orders;
