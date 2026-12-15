package com.copyrightsuk.copyright.shared.utility;

import com.copyrightsuk.copyright.shared.database.ModuleDatabases;
import com.copyrightsuk.copyright.shared.exception.ApiException;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class DurableJobs {
  private final JdbcTemplate jdbc;
  private final ObjectMapper json;
  private final Clock clock;
  private final ModuleDatabases databases;

  public DurableJobs(
      @org.springframework.beans.factory.annotation.Qualifier("operationsJdbc") JdbcTemplate jdbc,
      ObjectMapper json,
      Clock clock,
      ModuleDatabases databases) {
    this.databases = databases;
    this.jdbc = jdbc;
    this.json = json;
    this.clock = clock;
  }

  @Transactional
  public String enqueue(String type, String key, Object payload) {
    String id = UUID.randomUUID().toString();
    String data = json.writeValueAsString(payload);
    String source =
        switch (type) {
          case "PAYMENT_WEBHOOK" -> "payment";
          case "PROFILE_EXPORT" -> "privacy";
          case "SEND_EMAIL", "TRANSFER_CERTIFICATE", "REFUND_TRANSFER" -> "transfer";
          case "PREPARE_PAYMENT",
              "SEAL_VERSION",
              "CREATE_DUPLICATE_GRANT",
              "DISPATCH_NOTIFICATION",
              "RECONCILE_PAYMENT" ->
              "orders";
          default -> throw new IllegalArgumentException("Unregistered job producer");
        };
    // Handoff is atomic in the XA deployment. Only identifiers go in the producer journal.
    var producer = databases.jdbc(source);
    var outbox = source + ".outbox_message";
    var eventId = UUID.randomUUID();
    int fresh =
        producer.update(
            "insert into "
                + outbox
                + "(event_id,destination,event_type,dedup_key,payload) values (?,'operations',?,?,"
                + "jsonb_build_object('jobId',?::text)) on conflict (dedup_key) do nothing",
            eventId,
            type,
            key,
            id);
    if (fresh == 0)
      return jdbc.queryForObject(
          "select id from operations.durable_job where dedup_key=? and job_type=?",
          String.class,
          key,
          type);
    jdbc.update(
        "insert into operations.inbox_message(event_id,producer,event_type) values(?,?,?)",
        eventId,
        source,
        type);
    jdbc.update(
        "insert into"
            + " operations.durable_job(id,job_type,dedup_key,payload,status,attempts,available_at,created_at)"
            + " values (?,?,?,?::jsonb,'QUEUED',0,?,?) on conflict (dedup_key) do nothing",
        id,
        type,
        key,
        data,
        java.sql.Timestamp.from(clock.instant()),
        java.sql.Timestamp.from(clock.instant()));
    id =
        jdbc.queryForObject(
            "select id from operations.durable_job where dedup_key=?", String.class, key);
    jdbc.update(
        "insert into operations.event_outbox(id,job_id,event_type,created_at) values (?,?,?,?) on"
            + " conflict (job_id) do nothing",
        UUID.randomUUID().toString(),
        id,
        type,
        java.sql.Timestamp.from(clock.instant()));
    producer.update(
        "update " + outbox + " set attempts=1,delivered_at=now() where event_id=?", eventId);
    return id;
  }

  @Transactional
  public Optional<Job> claim() {
    var rows =
        jdbc.queryForList(
            "select id,job_type,payload,attempts from operations.durable_job where (status='QUEUED'"
                + " and available_at<=?) or (status='RUNNING' and lease_until<?) order by"
                + " created_at for update skip locked limit 1",
            java.sql.Timestamp.from(clock.instant()),
            java.sql.Timestamp.from(clock.instant()));
    if (rows.isEmpty()) return Optional.empty();
    var r = rows.getFirst();
    String id = (String) r.get("id"), lease = UUID.randomUUID().toString();
    int attempts = ((Number) r.get("attempts")).intValue() + 1;
    jdbc.update(
        "update operations.durable_job set status='RUNNING',attempts=?,lease_token=?,lease_until=?"
            + " where id=?",
        attempts,
        lease,
        java.sql.Timestamp.from(clock.instant().plusSeconds(900)),
        id);
    jdbc.update(
        "update operations.event_outbox set delivered_at=? where job_id=?",
        java.sql.Timestamp.from(clock.instant()),
        id);
    return Optional.of(
        new Job(
            id,
            (String) r.get("job_type"),
            json.readTree(r.get("payload").toString()),
            attempts,
            lease));
  }

  @Transactional
  public void complete(Job job) {
    if (jdbc.update(
            "update operations.durable_job set"
                + " status='COMPLETED',completed_at=?,lease_token=null,lease_until=null where id=?"
                + " and lease_token=?",
            java.sql.Timestamp.from(clock.instant()),
            job.id(),
            job.lease())
        != 1) throw ApiException.conflict("Job lease changed");
  }

  @Transactional
  public void fail(Job job, Throwable failure) {
    jdbc.update(
        "update operations.durable_job set"
            + " status=?,available_at=?,failure_code=?,lease_token=null,lease_until=null where id=?"
            + " and lease_token=?",
        job.attempts() >= 5 ? "FAILED" : "QUEUED",
        java.sql.Timestamp.from(
            clock.instant().plusSeconds(Math.min(300, 5L << Math.min(job.attempts(), 5)))),
        failure.getClass().getSimpleName(),
        job.id(),
        job.lease());
  }

  @Transactional
  public String retry(String id) {
    int changed =
        jdbc.update(
            "update operations.durable_job set"
                + " status='QUEUED',attempts=0,available_at=?,failure_code=null where id=? and"
                + " status='FAILED'",
            java.sql.Timestamp.from(clock.instant()),
            id);
    if (changed == 0) {
      if (jdbc.queryForObject(
              "select count(*) from operations.durable_job where id=?", Long.class, id)
          == 0) throw ApiException.missing();
      throw ApiException.conflict("Only failed jobs can be retried");
    }
    return id;
  }

  public record Job(String id, String type, JsonNode payload, int attempts, String lease) {}
}
