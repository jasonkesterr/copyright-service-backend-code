package com.copyrightsuk.copyright.shared.database;

import com.arjuna.ats.arjuna.common.ObjectStoreEnvironmentBean;
import com.arjuna.ats.arjuna.common.arjPropertyManager;
import com.arjuna.ats.internal.jta.transaction.arjunacore.TransactionSynchronizationRegistryImple;
import com.arjuna.common.internal.util.propertyservice.BeanPopulator;
import io.agroal.api.AgroalDataSource;
import io.agroal.api.security.NamePrincipal;
import io.agroal.api.security.SimplePassword;
import io.agroal.narayana.NarayanaTransactionIntegration;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Duration;
import org.postgresql.xa.PGXADataSource;

/** Per-process transaction manager. Each live replica must have its own stable node and journal. */
public final class Transactions {
  private Transactions() {}

  public static void configure(String node, Path journal) throws Exception {
    if (!node.matches("[a-zA-Z0-9_-]{1,28}")) throw new IllegalArgumentException("Invalid XA node");
    arjPropertyManager.getCoreEnvironmentBean().setNodeIdentifier(node);
    com.arjuna
        .ats
        .jta
        .common
        .jtaPropertyManager
        .getJTAEnvironmentBean()
        .setXaRecoveryNodes(java.util.List.of(node));
    var path = journal.toAbsolutePath().resolve(node).toString();
    arjPropertyManager.getObjectStoreEnvironmentBean().setObjectStoreDir(path);
    for (String key : new String[] {"communicationStore", "stateStore"})
      BeanPopulator.getNamedInstance(ObjectStoreEnvironmentBean.class, key).setObjectStoreDir(path);
    arjPropertyManager.getCoordinatorEnvironmentBean().setDefaultTimeout(60);
  }

  public static AgroalDataSource pool(
      String name, String url, String user, String password, int max) throws SQLException {
    return pool(name, url, user, password, max, null);
  }

  static AgroalDataSource pool(
      String name, String url, String user, String password, int max, Recovery recovery)
      throws SQLException {
    var integration =
        new NarayanaTransactionIntegration(
            com.arjuna.ats.jta.TransactionManager.transactionManager(),
            new TransactionSynchronizationRegistryImple(),
            name,
            false,
            recovery);
    return AgroalDataSource.from(
        new io.agroal.api.configuration.supplier.AgroalDataSourceConfigurationSupplier()
            .connectionPoolConfiguration(
                pool ->
                    pool.minSize(0)
                        .maxSize(max)
                        .acquisitionTimeout(Duration.ofSeconds(10))
                        .transactionIntegration(integration)
                        .connectionFactoryConfiguration(
                            factory ->
                                factory
                                    .connectionProviderClass(PGXADataSource.class)
                                    .jdbcUrl(url)
                                    .principal(new NamePrincipal(user))
                                    .credential(new SimplePassword(password)))));
  }
}
