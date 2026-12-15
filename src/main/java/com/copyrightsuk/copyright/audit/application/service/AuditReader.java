package com.copyrightsuk.copyright.audit.application.service;

import com.copyrightsuk.copyright.audit.api.controller.AuditController.Event;
import com.copyrightsuk.copyright.shared.utility.PageResponse;
import java.time.Instant;

public interface AuditReader {
  PageResponse<Event> list(String resourceId, Instant from, Instant to, int page, int pageSize);
}
