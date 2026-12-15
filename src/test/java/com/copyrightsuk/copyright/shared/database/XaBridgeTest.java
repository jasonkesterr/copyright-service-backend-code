package com.copyrightsuk.copyright.shared.database;

import static org.junit.jupiter.api.Assertions.*;

import com.arjuna.ats.jta.TransactionManager;
import java.io.*;
import java.nio.file.*;
import java.sql.*;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.postgresql.PostgreSQLContainer;

public class XaBridgeTest {
  static final String TABLE = "create table marker(id int primary key)";

  // Separate process, so no shared thread locals, JTA manager or connection can mask an RPC
  // failure.
  public static void main(String[] args) throws Exception {
    var dir = Path.of(args[0]);
    Transactions.configure("participant", dir);
    try (var pool =
        Transactions.pool("participant", args[1], args[2], System.getenv("TEST_DB_PASS"), 2)) {
      var rpc =
          TransactionRpc.server(
                  0,
                  dir.resolve("client.crt").toFile(),
                  dir.resolve("server.crt").toFile(),
                  dir.resolve("server.key").toFile(),
                  request -> {
                    try (var connection = pool.getConnection();
                        var statement =
                            connection.prepareStatement("insert into marker values (?)")) {
                      statement.setInt(1, request[0]);
                      statement.executeUpdate();
                      return request;
                    }
                  })
              .start();
      Files.writeString(dir.resolve("port"), Integer.toString(rpc.getPort()));
      rpc.awaitTermination();
    }
  }

  @Test
  void twoProcessesCommitAndRollback(@TempDir Path dir) throws Exception {
    for (String role : new String[] {"server", "client"}) {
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
      String url = pg.getJdbcUrl(), user = pg.getUsername(), password = pg.getPassword();
      String remote = url.substring(0, url.lastIndexOf('/') + 1) + "remote_branch";
      try (var db = DriverManager.getConnection(url, user, password)) {
        db.createStatement().execute("create database remote_branch");
        db.createStatement().execute(TABLE);
      }
      try (var db = DriverManager.getConnection(remote, user, password)) {
        db.createStatement().execute(TABLE);
      }
      Transactions.configure("coordinator", dir);
      var child =
          new ProcessBuilder(
                  System.getProperty("java.home") + "/bin/java",
                  "-Xmx200m",
                  "-cp",
                  System.getProperty(
                      "surefire.test.class.path", System.getProperty("java.class.path")),
                  XaBridgeTest.class.getName(),
                  dir.toString(),
                  remote,
                  user)
              .redirectOutput(dir.resolve("child.log").toFile())
              .redirectError(ProcessBuilder.Redirect.INHERIT);
      child.environment().put("TEST_DB_PASS", password);
      var process = child.start();
      try (var pool = Transactions.pool("coordinator", url, user, password, 2)) {
        for (int i = 0; i < 180 && process.isAlive() && !Files.exists(dir.resolve("port")); i++)
          Thread.sleep(1000);
        assertTrue(process.isAlive());
        var channel =
            TransactionRpc.connect(
                "127.0.0.1",
                Integer.parseInt(Files.readString(dir.resolve("port"))),
                dir.resolve("server.crt").toFile(),
                dir.resolve("client.crt").toFile(),
                dir.resolve("client.key").toFile());
        try {
          var tm = TransactionManager.transactionManager();
          tm.setTransactionTimeout(180);
          for (byte key : new byte[] {1, 2}) {
            tm.begin();
            try {
              try (var c = pool.getConnection()) {
                c.createStatement().executeUpdate("insert into marker values (" + key + ")");
              }
              var participant = new TransactionRpc.Participant(channel, 120);
              assertTrue(tm.getTransaction().enlistResource(participant));
              assertArrayEquals(new byte[] {key}, participant.execute(new byte[] {key}));
              if (key == 1) tm.commit();
              else tm.rollback();
            } finally {
              if (tm.getTransaction() != null) tm.rollback();
            }
          }
          for (var jdbc : new String[] {url, remote}) {
            try (var c = DriverManager.getConnection(jdbc, user, password);
                var rs = c.createStatement().executeQuery("select id from marker")) {
              assertTrue(rs.next());
              assertEquals(1, rs.getInt(1));
              assertFalse(rs.next());
            }
          }
        } finally {
          channel.shutdownNow();
        }
      } finally {
        process.destroy();
        if (!process.waitFor(15, TimeUnit.SECONDS)) process.destroyForcibly().waitFor();
      }
    }
  }
}
