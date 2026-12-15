package com.copyrightsuk.copyright.audit;

import java.time.Instant;

/** Versioned private wire contract. Never accept an arbitrary class, method or SQL statement. */
record AuditMessage(
    int version,
    String operation,
    String requestId,
    String actor,
    String action,
    String resource,
    String outcome,
    Instant from,
    Instant to,
    int page,
    int size) {}
