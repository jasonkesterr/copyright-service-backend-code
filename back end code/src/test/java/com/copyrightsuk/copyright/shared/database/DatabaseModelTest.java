package com.copyrightsuk.copyright.shared.database;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.*;
import java.sql.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;

class DatabaseModelTest {
  // Use PostgreSQL's interpretation of each definition, including composite keys and partial
  // indexes.
  static final String MODEL =
      """
      with relations as (
        select c.oid, n.nspname as owner_schema, c.relname as relation_name,
          pg_get_userbyid(c.relowner) as owner_role
        from pg_class c join pg_namespace n on n.oid=c.relnamespace
        where c.relkind='r' and n.nspname not like 'pg_%'
          and n.nspname not in ('public','information_schema') and c.relname<>'flyway_schema_history'
      )
      select jsonb_agg(jsonb_build_object(
        'schema',owner_schema,'name',relation_name,'owner',owner_role,
        'columns',(select jsonb_agg(jsonb_build_object('name',a.attname,'type',format_type(a.atttypid,a.atttypmod),
          'required', a.attnotnull, 'default',pg_get_expr(d.adbin,d.adrelid)) order by a.attnum)
          from pg_attribute a left join pg_attrdef d on d.adrelid=a.attrelid and d.adnum=a.attnum
          where a.attrelid=r.oid and a.attnum>0 and not a.attisdropped),
        'constraints',(select jsonb_agg(jsonb_build_object('type',k.contype,'name',k.conname,
          'columns',(select array_agg(attname order by seq) from unnest(k.conkey) with ordinality
            x(i,seq) join pg_attribute a on a.attnum=x.i and a.attrelid=r.oid),
          'ddl',pg_get_constraintdef(k.oid)) order by k.conname) from pg_constraint k where k.conrelid=r.oid),
        'indexes',(select jsonb_agg(pg_get_indexdef(i.indexrelid) order by pg_get_indexdef(i.indexrelid))
          from pg_index i where i.indrelid=r.oid),
        'triggers',(select jsonb_agg(pg_get_triggerdef(t.oid) order by t.tgname) from pg_trigger t
          where t.tgrelid=r.oid and not t.tgisinternal),
        'privileges',(select jsonb_agg(grantee||':'||privilege_type order by grantee,privilege_type)
          from information_schema.table_privileges where table_schema=r.owner_schema
          and table_name=r.relation_name)
      ) order by owner_schema,relation_name)::text from relations r
      """;

  private String single(Statement s, String sql) throws Exception {
    try (var rs = s.executeQuery(sql)) {
      assertTrue(rs.next());
      return rs.getString(1);
    }
  }

  private String snapshot(Statement s) throws Exception {
    s.execute("set search_path=pg_catalog");
    assertEquals(
        "0",
        single(
            s,
            """
            select count(*) from pg_constraint c join pg_class a on a.oid=c.conrelid
              join pg_class b on b.oid=c.confrelid where c.contype='f' and a.relnamespace<>b.relnamespace
            """));
    assertEquals("6", single(s, "select count(*) from registration.work_category"));
    assertEquals("9", single(s, "select count(*) from checkout.product"));
    assertEquals(
        "ARTISTIC,FILM_VIDEO,LITERARY,MUSIC,OTHER,SOFTWARE",
        single(s, "select string_agg(code,',' order by code) from registration.work_category"));
    assertEquals(
        "DUPLICATE_WORK_CD,DUPLICATE_WORK_USB,NOTICE_LABELS_SHEET,PAPER_CERTIFICATE",
        single(
            s, "select string_agg(code,',' order by code) from checkout.product where physical"));
    assertEquals("0", single(s, "select count(*) from pg_constraint where not convalidated"));
    return single(s, MODEL);
  }

  static void reject(Statement stmt, String state, String sql) {
    assertEquals(state, assertThrows(SQLException.class, () -> stmt.execute(sql)).getSQLState());
  }

  private void exercise(Statement s) throws Exception {
    for (var m : ModuleDatabases.MODULES) {
      s.execute("set role ukcs_" + m + "_app");
      for (var other : ModuleDatabases.MODULES)
        assertEquals(
            Boolean.toString(m.equals(other)),
            single(s, "select has_schema_privilege('" + other + "','USAGE')::text"));
      reject(s, "42501", "create table " + m + ".forbidden(i int)");
      reject(s, "42501", "delete from " + m + ".flyway_schema_history");
      s.execute("reset role");
      s.execute("set role ukcs_" + m + "_reader");
      assertEquals(
          "0",
          single(
              s,
              "select count(*) from information_schema.role_table_grants "
                  + "where grantee=current_user and privilege_type<>'SELECT'"));
      s.execute("reset role");
    }
    s.execute("set role ukcs_account_app");
    reject(s, "42501", "select id from registration.registration");
    s.execute("reset role");
    reject(
        s,
        "23503",
        "insert into"
            + " account.profile_address(profile_id,purpose,line1,city,postal_code,country_code)"
            + " values('absent','BILLING','a','b','c','GB')");
    reject(s, "23514", "insert into upload.upload_quota values('subject',-1)");
    reject(
        s,
        "23514",
        "insert into payment.payment_intent(id,order_id,amount_pence,currency,status)"
            + " values('pi','o',1,'USD','pending')");
    reject(
        s,
        "23514",
        "insert into duplicates.download_grant values('g',0,now(),'o','i','p','r','v',now(),2,3)");
    s.execute(
        "insert into audit.audit_event values"
            + " ('evt','actor','CREATE','work',now(),'test','SUCCESS')");
    reject(s, "23514", "update audit.audit_event set outcome='edited'");
    reject(s, "23514", "delete from audit.audit_event");
    s.execute("begin");
    s.execute(
        "insert into"
            + " registration.registration(id,revision,created_at,owner_id,title,category,creation_date,status,current_version_number)"
            + " values('r',0,now(),'subject','Example','ARTISTIC',current_date,'ACTIVE',1)");
    s.execute(
        "insert into"
            + " registration.registration_version(id,revision,created_at,registration_id,version_number,status)"
            + " values('v',0,now(),'r',1,'PROCESSING')");
    s.execute("insert into registration.work_author values('r',0,'Example','author','GB',true)");
    s.execute("commit");
    String seal =
        "update registration.registration_version set"
            + " status='SEALED',deposited_at=now(),manifest_sha256=repeat('a',64),manifest_sha512=repeat('b',128),timestamp_token_ref='token'";
    reject(s, "23514", seal);
    s.execute(
        "insert into registration.version_file"
            + " values('v',0,'f','name','text/plain',1,repeat('1',64),repeat('2',128),'SEALED','vault','object','pin')");
    s.execute(seal);
    reject(s, "23514", "delete from registration.version_file");
    reject(s, "23514", "update registration.registration_version set version_number=2");
    reject(
        s,
        "23505",
        "insert into"
            + " registration.registration_version(id,revision,created_at,registration_id,version_number,status)"
            + " values('other',0,now(),'r',1,'DRAFT')");
    s.execute("begin");
    s.execute("insert into upload.upload_quota values('rolled-back',5)");
    s.execute("rollback");
    assertEquals("0", single(s, "select count(*) from upload.upload_quota"));
  }

  @Test
  void flywayStandaloneIsolationAndRestore() throws Exception {
    try (var pg =
        new PostgreSQLContainer("postgres:17-alpine")
            .withCommand("postgres", "-c", "max_prepared_transactions=100")) {
      pg.start();
      String url = pg.getJdbcUrl(), user = pg.getUsername(), pw = pg.getPassword();
      String base = url.substring(0, url.lastIndexOf('/') + 1);
      try (var db = DriverManager.getConnection(url, user, pw);
          var s = db.createStatement()) {
        s.execute("create database standalone");
        s.execute("create database restored");
        var split = new TreeMap<String, String>();
        for (var m : ModuleDatabases.MODULES) {
          ModuleDatabases.provision(db, m);
          ModuleDatabases.migrate(m, url, user, pw).validate();
          s.execute("create database split_" + m);
          var separate = base + "split_" + m;
          try (var detached = DriverManager.getConnection(separate, user, pw)) {
            ModuleDatabases.provision(detached, m);
            ModuleDatabases.migrate(m, separate, user, pw).validate();
            try (var module = detached.createStatement()) {
              assertEquals(
                  "1",
                  single(
                      module,
                      "select count(*) from information_schema.tables where"
                          + " table_name='flyway_schema_history'"));
              module.execute("set search_path=pg_catalog");
              split.put(m, single(module, MODEL));
            }
          }
        }
        var model = snapshot(s);
        for (var module : split.entrySet()) {
          String subset =
              single(
                  s,
                  MODEL.replace(
                      "where c.relkind='r'",
                      "where c.relkind='r' and n.nspname='" + module.getKey() + "'"));
          assertTrue(
              subset.equals(module.getValue()), "Split database differs for " + module.getKey());
        }
        Files.writeString(Path.of("target/database-model.json"), model);
        try (var alt = DriverManager.getConnection(base + "standalone", user, pw);
            var sql = alt.createStatement()) {
          for (var file : List.of("roles", "schema", "constraints", "indexes", "seed"))
            sql.execute(Files.readString(Path.of("database_" + file + ".sql")));
          assertTrue(model.equals(snapshot(sql)), "Standalone SQL differs from Flyway");
          sql.execute("create table public.flyway_schema_history(i int)");
          assertThrows(SQLException.class, () -> ModuleDatabases.provision(alt, "account"));
        }
        exercise(s);
        var dump =
            pg.execInContainer(
                "pg_dump", "-Fc", "-U", user, "-d", pg.getDatabaseName(), "-f", "/tmp/check.dump");
        assertEquals(0, dump.getExitCode(), dump.getStderr());
        var restore =
            pg.execInContainer(
                "pg_restore", "--exit-on-error", "-U", user, "-d", "restored", "/tmp/check.dump");
        assertEquals(0, restore.getExitCode(), restore.getStderr());
        try (var restored = DriverManager.getConnection(base + "restored", user, pw);
            var check = restored.createStatement()) {
          String recovered = snapshot(check);
          Files.writeString(Path.of("target/restored-model.json"), recovered);
          assertTrue(model.equals(recovered), "Restore differs from Flyway");
          assertEquals(
              "1",
              single(
                  check, "select count(*) from registration.version_file where status='SEALED'"));
          reject(check, "23514", "delete from audit.audit_event");
        }
      }
    }
  }
}
