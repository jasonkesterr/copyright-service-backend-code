package com.copyrightsuk.copyright.operations.application.service;

import com.copyrightsuk.copyright.shared.utility.*;
import com.copyrightsuk.copyright.upload.UploadApi;
import java.util.*;
import org.springframework.scheduling.annotation.Scheduled;

@org.springframework.stereotype.Component
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
    name = "copyright.workers.enabled",
    matchIfMissing = true)
public class JobDispatcher {
  private final Map<String, JobHandler> handlers = new HashMap<>();
  private final DurableJobs jobs;
  private final UploadApi uploads;

  public JobDispatcher(List<JobHandler> handlers, DurableJobs jobs, UploadApi uploads) {
    this.jobs = jobs;
    this.uploads = uploads;
    for (var h : handlers)
      if (this.handlers.put(h.type(), h) != null)
        throw new IllegalStateException("Duplicate handler " + h.type());
  }

  @Scheduled(fixedDelay = 500)
  public void dispatch() {
    jobs.claim()
        .ifPresent(
            job -> {
              try {
                var handler = handlers.get(job.type());
                if (handler == null) throw new IllegalStateException("No handler");
                handler.handle(job.id(), job.payload());
                jobs.complete(job);
              } catch (RuntimeException e) {
                jobs.fail(job, e);
                org.slf4j.LoggerFactory.getLogger(getClass())
                    .warn("Job {} failed with {}", job.id(), e.getClass().getSimpleName());
              }
            });
  }

  @Scheduled(fixedDelay = 1500)
  public void scan() {
    uploads.verifyStaged();
  }

  @Scheduled(fixedDelay = 60000)
  public void reconcile() {
    uploads.reconcileExpired();
  }
}
