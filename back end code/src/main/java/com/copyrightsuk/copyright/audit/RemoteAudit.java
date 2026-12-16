package com.copyrightsuk.copyright.audit;

import com.copyrightsuk.copyright.audit.api.controller.AuditController.Event;
import com.copyrightsuk.copyright.audit.application.service.AuditReader;
import com.copyrightsuk.copyright.shared.database.*;
import com.copyrightsuk.copyright.shared.utility.PageResponse;
import java.io.File;
import java.time.Instant;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Service
@ConditionalOnProperty(name = "copyright.audit.remote", havingValue = "true")
@Transactional
public class RemoteAudit implements AuditApi, AuditReader, AutoCloseable {
  private final RemoteBranch branch;
  private final JsonMapper json = JsonMapper.builder().build();

  public RemoteAudit(ModuleDatabases db, Environment env) throws Exception {
    branch =
        new RemoteBranch(
            db,
            TransactionRpc.connect(
                env.getRequiredProperty("copyright.audit.host"),
                env.getRequiredProperty("copyright.audit.port", Integer.class),
                new File(env.getRequiredProperty("copyright.audit.trust")),
                new File(env.getRequiredProperty("copyright.audit.cert")),
                new File(env.getRequiredProperty("copyright.audit.key"))));
  }

  @Override
  public void record(String actor, String action, String resource, String outcome) {
    String request = Optional.ofNullable(org.slf4j.MDC.get("requestId")).orElse("background");
    branch.invoke(
        json.writeValueAsBytes(
            new AuditMessage(
                1, "append", request, actor, action, resource, outcome, null, null, 0, 0)));
  }

  @Override
  public PageResponse<Event> list(
      String resourceId, Instant from, Instant to, int page, int pageSize) {
    var query =
        new AuditMessage(1, "list", null, null, null, resourceId, null, from, to, page, pageSize);
    return json.readValue(branch.invoke(json.writeValueAsBytes(query)), new TypeReference<>() {});
  }

  public void close() {
    branch.close();
  }
}
