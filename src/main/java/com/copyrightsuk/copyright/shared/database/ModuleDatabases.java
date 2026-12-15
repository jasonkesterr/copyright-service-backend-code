package com.copyrightsuk.copyright.shared.database;

import io.agroal.api.AgroalDataSource;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.sql.*;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** SQL names are selected only from this fixed module list, never from request parameters. */
@Component
public final class ModuleDatabases implements AutoCloseable {
  public static final List<String> MODULES =
      List.of(
          "account",
          "audit",
          "checkout",
          "duplicates",
          "evidence",
          "fulfillment",
          "gateway",
          "operations",
          "orders",
          "payment",
          "privacy",
          "registration",
          "transfer",
          "upload");
  private final Recovery recovery;
  private final Map<String, AgroalDataSource> pools = new LinkedHashMap<>();

  @org.springframework.beans.factory.annotation.Autowired
  public ModuleDatabases(Environment env, ObjectProvider<JdbcConnectionDetails> details)
      throws Exception {
    this(
        env,
        env.matchesProfiles("local", "test") ? details.getIfAvailable() : null,
        env.getProperty("copyright.audit.remote", Boolean.class, false)
            ? MODULES.stream().filter(m -> !m.equals("audit")).toList()
            : MODULES,
        env.matchesProfiles("local", "test"));
  }

  public static ModuleDatabases auditOnly(Environment env) throws Exception {
    return new ModuleDatabases(env, null, List.of("audit"), false);
  }

  private ModuleDatabases(
      Environment env, JdbcConnectionDetails defaults, List<String> modules, boolean local)
      throws Exception {
    String node =
        local
            ? env.getProperty("copyright.xa.node", "local")
            : env.getRequiredProperty("copyright.xa.node");
    Path journal =
        Path.of(
            local
                ? env.getProperty("copyright.xa.journal", "local-data/xa")
                : env.getRequiredProperty("copyright.xa.journal"));
    Transactions.configure(node, journal);
    recovery = new Recovery();
    try {
      for (String m : modules) {
        String prefix = "copyright.database." + m + ".";
        String url = env.getProperty(prefix + "url");
        if (url == null)
          url =
              defaults == null
                  ? env.getRequiredProperty("spring.datasource.url")
                  : defaults.getJdbcUrl();
        String user, password;
        if (local) {
          var admin =
              defaults == null
                  ? env.getRequiredProperty("spring.datasource.username")
                  : defaults.getUsername();
          var secret =
              defaults == null
                  ? env.getRequiredProperty("spring.datasource.password")
                  : defaults.getPassword();
          if (secret == null || secret.isBlank())
            throw new IllegalArgumentException("Missing local database password");
          var suffix =
              HexFormat.of()
                  .formatHex(
                      MessageDigest.getInstance("SHA-256")
                          .digest((m + "|" + url + "|" + secret).getBytes(StandardCharsets.UTF_8)));
          user = "ukcs_local_" + m + "_" + suffix.substring(0, 10);
          password = suffix.substring(10);
          try (var c = DriverManager.getConnection(url, admin, secret)) {
            provision(c, m);
            try (var s = c.createStatement()) {
              s.execute(
                  "do $$ begin if not exists (select from pg_roles where rolname='"
                      + user
                      + "') then create role "
                      + user
                      + " login password '"
                      + password
                      + "' in role ukcs_"
                      + m
                      + "_app; end if; end $$");
            }
          }
          migrate(m, url, admin, secret);
        } else {
          user = env.getRequiredProperty(prefix + "username");
          password = env.getRequiredProperty(prefix + "password");
          if (env.getProperty("copyright.database.migrate", Boolean.class, false))
            migrate(
                m,
                url,
                env.getRequiredProperty(prefix + "migrator"),
                env.getRequiredProperty(prefix + "migration-password"));
        }
        var pool =
            Transactions.pool(
                m,
                url,
                user,
                password,
                env.getProperty(prefix + "pool-size", Integer.class, 4),
                recovery);
        pools.put(m, pool);
        try (var c = pool.getConnection();
            var s = c.createStatement()) {
          try (var r =
              s.executeQuery(
                  "select current_setting('max_prepared_transactions')::int > 0"
                      + " and pg_has_role(current_user,'ukcs_"
                      + m
                      + "_app','USAGE')"
                      + " and not has_schema_privilege('"
                      + m
                      + "','CREATE')"
                      + " and not exists(select from pg_namespace where nspname in ('"
                      + String.join("','", MODULES)
                      + "') and nspname<>'"
                      + m
                      + "' and has_schema_privilege(oid,'USAGE'))")) {
            if (!r.next() || !r.getBoolean(1))
              throw new IllegalStateException("Unsafe runtime grants or XA disabled: " + m);
          }
        }
      }
      recovery.start(pools.size());
    } catch (Exception e) {
      close();
      throw e;
    }
  }

  public static void provision(Connection c, String module) throws Exception {
    if (!MODULES.contains(module)) throw new IllegalArgumentException("Unknown module");
    var file = new ClassPathResource("db/bootstrap/" + module + ".sql");
    try (var statement = c.createStatement()) {
      statement.execute(file.getContentAsString(StandardCharsets.UTF_8));
    }
  }

  public static Flyway migrate(String m, String url, String admin, String password) {
    if (!MODULES.contains(m)) throw new IllegalArgumentException("Unknown module");
    var fw =
        Flyway.configure()
            .dataSource(url, admin, password)
            .schemas(m)
            .defaultSchema(m)
            .createSchemas(false)
            .cleanDisabled(true)
            .baselineOnMigrate(false)
            .initSql("set role ukcs_" + m + "_owner")
            .locations("classpath:db/migration/" + m)
            .load();
    fw.migrate();
    return fw;
  }

  Recovery recovery() {
    return recovery;
  }

  public AgroalDataSource pool(String m) {
    return Objects.requireNonNull(pools.get(m), m);
  }

  public JdbcTemplate jdbc(String m) {
    return new JdbcTemplate(pool(m));
  }

  @Override
  public void close() {
    try {
      recovery.close();
    } finally {
      pools.values().forEach(AgroalDataSource::close);
    }
  }
}
