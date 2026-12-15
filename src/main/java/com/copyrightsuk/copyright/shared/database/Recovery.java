package com.copyrightsuk.copyright.shared.database;

import com.arjuna.ats.arjuna.recovery.RecoveryManager;
import com.arjuna.ats.internal.jta.recovery.arjunacore.XARecoveryModule;
import com.arjuna.ats.jta.recovery.XAResourceRecoveryHelper;
import java.util.IdentityHashMap;
import java.util.Map;
import javax.transaction.xa.XAResource;
import org.jboss.tm.XAResourceRecovery;
import org.jboss.tm.XAResourceRecoveryRegistry;

/** Register each pool under its own PostgreSQL login. Start scanning only after all pools exist. */
final class Recovery implements XAResourceRecoveryRegistry, AutoCloseable {
  private final RecoveryManager manager =
      RecoveryManager.manager(RecoveryManager.DIRECT_MANAGEMENT);
  private final Map<XAResourceRecovery, XAResourceRecoveryHelper> helpers = new IdentityHashMap<>();
  private final XARecoveryModule module =
      manager.getModules().stream()
          .filter(XARecoveryModule.class::isInstance)
          .map(XARecoveryModule.class::cast)
          .findFirst()
          .orElseThrow(() -> new IllegalStateException("Missing XA recovery module"));

  @Override
  public synchronized void addXAResourceRecovery(XAResourceRecovery provider) {
    var helper =
        new XAResourceRecoveryHelper() {
          public boolean initialise(String ignored) {
            return true;
          }

          public XAResource[] getXAResources() {
            return provider.getXAResources();
          }
        };
    helpers.put(provider, helper);
    module.addXAResourceRecoveryHelper(helper);
  }

  @Override
  public synchronized void removeXAResourceRecovery(XAResourceRecovery provider) {
    var helper = helpers.remove(provider);
    if (helper != null) module.removeXAResourceRecoveryHelper(helper);
  }

  void start(int minimum) {
    if (helpers.size() < minimum) throw new IllegalStateException("Missing XA recovery resources");
    manager.startRecoveryManagerThread();
  }

  @Override
  public void close() {
    manager.terminate();
  }
}
