package com.copyrightsuk.copyright.shared.database;

import java.util.Map;
import javax.sql.DataSource;
import org.springframework.context.annotation.*;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.jta.JtaTransactionManager;

@Configuration(proxyBeanMethods = false)
public class PersistenceUnits {
  private static final String ROOT = "com.copyrightsuk.copyright.";

  @Bean
  public JtaTransactionManager transactionManager(ModuleDatabases databases) {
    return new JtaTransactionManager(
        com.arjuna.ats.jta.UserTransaction.userTransaction(),
        com.arjuna.ats.jta.TransactionManager.transactionManager());
  }

  @Bean
  DataSource dataSource(ModuleDatabases databases) {
    return databases.pool("gateway");
  }

  @Bean
  @Primary
  JdbcTemplate jdbcTemplate(DataSource dataSource) {
    return new JdbcTemplate(dataSource);
  }

  static LocalContainerEntityManagerFactoryBean unit(String name, ModuleDatabases db) {
    var emf = new LocalContainerEntityManagerFactoryBean();
    emf.setPersistenceUnitName(name);
    emf.setPackagesToScan(ROOT + name + ".infrastructure.persistence");
    emf.setJtaDataSource(db.pool(name));
    emf.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
    emf.setJpaPropertyMap(
        Map.of(
            "hibernate.transaction.jta.platform",
                "org.hibernate.engine.transaction.jta.platform.internal.JBossStandAloneJtaPlatform",
            "hibernate.transaction.coordinator_class", "jta",
            "hibernate.hbm2ddl.auto", "validate",
            "hibernate.default_schema", name,
            "hibernate.jdbc.time_zone", "UTC",
            "hibernate.physical_naming_strategy",
                "org.hibernate.boot.model.naming.PhysicalNamingStrategySnakeCaseImpl",
            "hibernate.type.json_format_mapper",
                "org.hibernate.type.format.jackson.Jackson3JsonFormatMapper",
            "hibernate.default_batch_fetch_size", "32"));
    return emf;
  }

  @Bean
  JdbcTemplate accountJdbc(ModuleDatabases db) {
    return db.jdbc("account");
  }

  @Bean
  JdbcTemplate operationsJdbc(ModuleDatabases db) {
    return db.jdbc("operations");
  }

  @Bean
  JdbcTemplate fulfillmentJdbc(ModuleDatabases db) {
    return db.jdbc("fulfillment");
  }

  @Bean
  JdbcTemplate paymentJdbc(ModuleDatabases db) {
    return db.jdbc("payment");
  }

  @Bean
  JdbcTemplate uploadJdbc(ModuleDatabases db) {
    return db.jdbc("upload");
  }

  @Configuration(proxyBeanMethods = false)
  @EnableJpaRepositories(
      basePackages = ROOT + "account.infrastructure.repository",
      entityManagerFactoryRef = "accountEmf")
  static class AccountUnit {
    @Bean
    LocalContainerEntityManagerFactoryBean accountEmf(ModuleDatabases db) {
      return unit("account", db);
    }
  }

  @Configuration(proxyBeanMethods = false)
  @EnableJpaRepositories(
      basePackages = ROOT + "audit.infrastructure.repository",
      entityManagerFactoryRef = "auditEmf")
  @org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
      name = "copyright.audit.remote",
      havingValue = "false",
      matchIfMissing = true)
  public static class AuditUnit {
    @Bean
    LocalContainerEntityManagerFactoryBean auditEmf(ModuleDatabases db) {
      return unit("audit", db);
    }
  }

  @Configuration(proxyBeanMethods = false)
  @EnableJpaRepositories(
      basePackages = ROOT + "checkout.infrastructure.repository",
      entityManagerFactoryRef = "checkoutEmf")
  static class CheckoutUnit {
    @Bean
    LocalContainerEntityManagerFactoryBean checkoutEmf(ModuleDatabases db) {
      return unit("checkout", db);
    }
  }

  @Configuration(proxyBeanMethods = false)
  @EnableJpaRepositories(
      basePackages = ROOT + "duplicates.infrastructure.repository",
      entityManagerFactoryRef = "duplicatesEmf")
  static class DuplicatesUnit {
    @Bean
    LocalContainerEntityManagerFactoryBean duplicatesEmf(ModuleDatabases db) {
      return unit("duplicates", db);
    }
  }

  @Configuration(proxyBeanMethods = false)
  @EnableJpaRepositories(
      basePackages = ROOT + "evidence.infrastructure.repository",
      entityManagerFactoryRef = "evidenceEmf")
  static class EvidenceUnit {
    @Bean
    LocalContainerEntityManagerFactoryBean evidenceEmf(ModuleDatabases db) {
      return unit("evidence", db);
    }
  }

  @Configuration(proxyBeanMethods = false)
  @EnableJpaRepositories(
      basePackages = ROOT + "orders.infrastructure.repository",
      entityManagerFactoryRef = "ordersEmf")
  static class OrdersUnit {
    @Bean
    LocalContainerEntityManagerFactoryBean ordersEmf(ModuleDatabases db) {
      return unit("orders", db);
    }
  }

  @Configuration(proxyBeanMethods = false)
  @EnableJpaRepositories(
      basePackages = ROOT + "privacy.infrastructure.repository",
      entityManagerFactoryRef = "privacyEmf")
  static class PrivacyUnit {
    @Bean
    LocalContainerEntityManagerFactoryBean privacyEmf(ModuleDatabases db) {
      return unit("privacy", db);
    }
  }

  @Configuration(proxyBeanMethods = false)
  @EnableJpaRepositories(
      basePackages = ROOT + "registration.infrastructure.repository",
      entityManagerFactoryRef = "registrationEmf")
  static class RegistrationUnit {
    @Bean
    LocalContainerEntityManagerFactoryBean registrationEmf(ModuleDatabases db) {
      return unit("registration", db);
    }
  }

  @Configuration(proxyBeanMethods = false)
  @EnableJpaRepositories(
      basePackages = ROOT + "transfer.infrastructure.repository",
      entityManagerFactoryRef = "transferEmf")
  static class TransferUnit {
    @Bean
    LocalContainerEntityManagerFactoryBean transferEmf(ModuleDatabases db) {
      return unit("transfer", db);
    }
  }

  @Configuration(proxyBeanMethods = false)
  @EnableJpaRepositories(
      basePackages = ROOT + "upload.infrastructure.repository",
      entityManagerFactoryRef = "uploadEmf")
  static class UploadUnit {
    @Bean
    LocalContainerEntityManagerFactoryBean uploadEmf(ModuleDatabases db) {
      return unit("upload", db);
    }
  }
}
