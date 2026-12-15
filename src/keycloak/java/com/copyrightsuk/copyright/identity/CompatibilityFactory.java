package com.copyrightsuk.copyright.identity;

import org.keycloak.Config;
import org.keycloak.models.*;
import org.keycloak.services.resource.*;

public final class CompatibilityFactory implements RealmResourceProviderFactory {
  public String getId() {
    return "copyright-compat";
  }

  public RealmResourceProvider create(KeycloakSession session) {
    return new RealmResourceProvider() {
      public Object getResource() {
        return new CompatibilityResource(session);
      }

      public void close() {}
    };
  }

  public void init(Config.Scope config) {}

  public void postInit(KeycloakSessionFactory factory) {}

  public void close() {}
}
