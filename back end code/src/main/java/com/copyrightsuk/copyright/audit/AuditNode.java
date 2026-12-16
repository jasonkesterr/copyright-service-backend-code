package com.copyrightsuk.copyright.audit;

import com.copyrightsuk.copyright.audit.application.service.AuditReader;
import com.copyrightsuk.copyright.audit.application.service.AuditService;
import com.copyrightsuk.copyright.shared.database.*;
import java.io.File;
import java.time.Clock;
import org.slf4j.MDC;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import tools.jackson.databind.json.JsonMapper;

/**
 * Dedicated process with just audit JPA, a private mTLS listener and no HTTP or admin credentials.
 */
public final class AuditNode {
  private AuditNode() {}

  @EnableTransactionManagement
  static class TransactionsEnabled {}

  public static void serve() throws Exception {
    try (var context = new AnnotationConfigApplicationContext()) {
      var env = context.getEnvironment();
      int port = env.getRequiredProperty("copyright.audit.port", Integer.class);
      if (port < 1 || port > 65535) throw new IllegalArgumentException("Invalid audit port");
      context.registerBean(
          ModuleDatabases.class,
          () -> {
            try {
              return ModuleDatabases.auditOnly(env);
            } catch (Exception e) {
              throw new IllegalStateException("Audit persistence unavailable", e);
            }
          });
      context.registerBean(Clock.class, Clock::systemUTC);
      context.registerBean(
          "transactionManager",
          org.springframework.transaction.jta.JtaTransactionManager.class,
          () -> new PersistenceUnits().transactionManager(context.getBean(ModuleDatabases.class)));
      context.register(
          TransactionsEnabled.class, PersistenceUnits.AuditUnit.class, AuditService.class);
      context.refresh();
      var writer = context.getBean(AuditApi.class);
      var reader = context.getBean(AuditReader.class);
      var json = JsonMapper.builder().build();
      var server =
          TransactionRpc.server(
                  port,
                  new File(env.getRequiredProperty("copyright.audit.trust")),
                  new File(env.getRequiredProperty("copyright.audit.cert")),
                  new File(env.getRequiredProperty("copyright.audit.key")),
                  data -> {
                    var msg = json.readValue(data, AuditMessage.class);
                    if (msg.version() != 1)
                      throw new IllegalArgumentException("Unknown audit protocol");
                    return switch (msg.operation()) {
                      case "append" -> {
                        try (var ignored = MDC.putCloseable("requestId", msg.requestId())) {
                          writer.record(msg.actor(), msg.action(), msg.resource(), msg.outcome());
                        }
                        yield new byte[0];
                      }
                      case "list" ->
                          json.writeValueAsBytes(
                              reader.list(
                                  msg.resource(), msg.from(), msg.to(), msg.page(), msg.size()));
                      default -> throw new IllegalArgumentException("Unknown audit operation");
                    };
                  })
              .start();
      Thread hook = new Thread(server::shutdown);
      Runtime.getRuntime().addShutdownHook(hook);
      try {
        server.awaitTermination();
      } finally {
        server.shutdownNow();
      }
    }
  }
}
