@org.springframework.modulith.ApplicationModule(
    allowedDependencies = {
      "shared",
      "registration",
      "upload",
      "orders",
      "audit",
      "registration::dto",
      "upload::dto",
      "orders::dto"
    })
package com.copyrightsuk.copyright.evidence;
