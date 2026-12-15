package com.copyrightsuk.copyright.audit;

public interface AuditApi {
  void record(String actorId, String action, String resourceId, String outcome);
}
