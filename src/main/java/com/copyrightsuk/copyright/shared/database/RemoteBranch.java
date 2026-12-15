package com.copyrightsuk.copyright.shared.database;

import com.arjuna.ats.internal.jta.transaction.arjunacore.TransactionSynchronizationRegistryImple;
import com.arjuna.ats.jta.TransactionManager;
import io.grpc.ManagedChannel;
import javax.transaction.xa.XAResource;
import org.jboss.tm.XAResourceRecovery;

/** One subordinate branch per destination per transaction, including repeated facade calls. */
public final class RemoteBranch implements AutoCloseable {
  private final ManagedChannel channel;
  private final Recovery recovery;
  private final XAResourceRecovery provider;
  private final TransactionSynchronizationRegistryImple registry =
      new TransactionSynchronizationRegistryImple();

  public RemoteBranch(ModuleDatabases db, ManagedChannel channel) {
    this.channel = channel;
    this.recovery = db.recovery();
    this.provider = () -> new XAResource[] {new TransactionRpc.Participant(channel)};
    recovery.addXAResourceRecovery(provider);
  }

  public byte[] invoke(byte[] payload) {
    try {
      var tx = TransactionManager.transactionManager().getTransaction();
      if (tx == null) throw new IllegalStateException("Missing global transaction");
      var resource = (TransactionRpc.Participant) registry.getResource(this);
      if (resource == null) {
        resource = new TransactionRpc.Participant(channel);
        if (!tx.enlistResource(resource)) throw new IllegalStateException("Enlistment rejected");
        registry.putResource(this, resource);
      }
      return resource.execute(payload);
    } catch (Exception failure) {
      if (registry.getTransactionKey() != null) registry.setRollbackOnly();
      throw new IllegalStateException("Private participant failed", failure);
    }
  }

  public void close() {
    recovery.removeXAResourceRecovery(provider);
    channel.shutdownNow();
  }
}
