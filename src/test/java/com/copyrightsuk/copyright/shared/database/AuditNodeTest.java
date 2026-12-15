package com.copyrightsuk.copyright.shared.database;

import static org.junit.jupiter.api.Assertions.*;

import com.copyrightsuk.copyright.CopyrightServiceApplication;
import com.copyrightsuk.copyright.audit.RemoteAudit;
import java.net.*;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;
import org.testcontainers.postgresql.PostgreSQLContainer;

class AuditNodeTest {
  @Test
  void auditParticipantRunsFromTheSameApplication(@TempDir Path dir) throws Exception {
    for (String role : List.of("server", "client")) {
      var openssl =
          new ProcessBuilder(
                  "openssl",
                  "req",
                  "-newkey",
                  "ec",
                  "-pkeyopt",
                  "ec_paramgen_curve:prime256v1",
                  "-nodes",
                  "-x509",
                  "-days",
                  "1",
                  "-subj",
                  "/CN=" + role,
                  "-addext",
                  "subjectAltName=IP:127.0.0.1",
                  "-keyout",
                  role + ".key",
                  "-out",
                  role + ".crt")
              .directory(dir.toFile())
              .start();
      assertEquals(0, openssl.waitFor());
    }
    try (var pg =
        new PostgreSQLContainer("postgres:17-alpine")
            .withCommand("postgres", "-c", "max_prepared_transactions=48")) {
      pg.start();
      String local = pg.getJdbcUrl(), user = pg.getUsername(), password = pg.getPassword();
      String remote = local.substring(0, local.lastIndexOf('/') + 1) + "audit_node";
      String secret = UUID.randomUUID().toString();
      try (var c = DriverManager.getConnection(local, user, password);
          var sql = c.createStatement()) {
        sql.execute("create database audit_node");
        ModuleDatabases.provision(c, "audit");
        sql.execute(
            "create role audit_gateway login password '" + secret + "' in role ukcs_audit_app");
        sql.execute(
            "create role audit_participant login password '" + secret + "' in role ukcs_audit_app");
      }
      try (var c = DriverManager.getConnection(remote, user, password)) {
        ModuleDatabases.provision(c, "audit");
      }
      for (String url : List.of(local, remote))
        ModuleDatabases.migrate("audit", url, user, password);
      int port;
      try (var free = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
        port = free.getLocalPort();
      }
      var launch =
          new ProcessBuilder(
                  System.getProperty("java.home") + "/bin/java",
                  "-Xmx280m",
                  "-cp",
                  System.getProperty(
                      "surefire.test.class.path", System.getProperty("java.class.path")),
                  CopyrightServiceApplication.class.getName())
              .redirectErrorStream(true)
              .redirectOutput(Path.of("target/audit-child.log").toFile());
      var vars = launch.environment();
      vars.keySet().removeIf(k -> k.startsWith("COPYRIGHT_") || k.startsWith("SPRING_"));
      vars.put("COPYRIGHT_RUNTIME", "audit");
      vars.put("COPYRIGHT_XA_NODE", "participant");
      vars.put("COPYRIGHT_XA_JOURNAL", dir.toString());
      vars.put("COPYRIGHT_DATABASE_AUDIT_URL", remote);
      vars.put("COPYRIGHT_DATABASE_AUDIT_USERNAME", "audit_participant");
      vars.put("COPYRIGHT_DATABASE_AUDIT_PASSWORD", secret);
      vars.put("COPYRIGHT_AUDIT_PORT", String.valueOf(port));
      vars.put("COPYRIGHT_AUDIT_CERT", dir.resolve("server.crt").toString());
      vars.put("COPYRIGHT_AUDIT_KEY", dir.resolve("server.key").toString());
      vars.put("COPYRIGHT_AUDIT_TRUST", dir.resolve("client.crt").toString());
      var settings =
          new MockEnvironment()
              .withProperty("copyright.xa.node", "coordinator")
              .withProperty("copyright.xa.journal", dir.toString())
              .withProperty("copyright.database.audit.url", local)
              .withProperty("copyright.database.audit.username", "audit_gateway")
              .withProperty("copyright.database.audit.password", secret)
              .withProperty("copyright.audit.host", "127.0.0.1")
              .withProperty("copyright.audit.port", String.valueOf(port))
              .withProperty("copyright.audit.cert", dir.resolve("client.crt").toString())
              .withProperty("copyright.audit.key", dir.resolve("client.key").toString())
              .withProperty("copyright.audit.trust", dir.resolve("server.crt").toString());
      var process = launch.start();
      try (var db = ModuleDatabases.auditOnly(settings);
          var audit = new RemoteAudit(db, settings)) {
        for (int i = 0; i < 240 && process.isAlive(); i++) {
          try (var probe = new Socket("127.0.0.1", port)) {
            break;
          } catch (ConnectException notReady) {
            Thread.sleep(1000);
          }
        }
        assertTrue(process.isAlive(), "See target/audit-child.log");
        var tm = com.arjuna.ats.jta.TransactionManager.transactionManager();
        tm.setTransactionTimeout(120);
        for (boolean commit : List.of(true, false)) {
          tm.begin();
          try {
            String id = commit ? "keep" : "discard";
            db.jdbc("audit")
                .update(
                    "insert into audit.audit_event values(?,?,?,?,now(),?,?)",
                    id,
                    "subject",
                    "ORDER",
                    id,
                    "request",
                    "SUCCESS");
            audit.record("subject", "TRANSFER", id, "SUCCESS");
            audit.record("subject", "APPROVE", id, "SUCCESS");
            if (commit) tm.commit();
            else tm.rollback();
          } finally {
            if (tm.getTransaction() != null) tm.rollback();
          }
        }
        assertEquals(
            1,
            db.jdbc("audit")
                .queryForObject("select count(*) from audit.audit_event", Integer.class));
        tm.begin();
        try {
          var result = audit.list(null, null, null, 1, 20);
          assertEquals(2, result.pagination().totalItems());
          assertTrue(result.items().stream().allMatch(event -> "keep".equals(event.resourceId())));
          assertEquals(0, audit.list("discard", null, null, 1, 20).items().size());
          tm.commit();
        } finally {
          if (tm.getTransaction() != null) tm.rollback();
        }
      } finally {
        process.destroy();
        if (!process.waitFor(15, TimeUnit.SECONDS)) process.destroyForcibly().waitFor();
      }
    }
  }
}
