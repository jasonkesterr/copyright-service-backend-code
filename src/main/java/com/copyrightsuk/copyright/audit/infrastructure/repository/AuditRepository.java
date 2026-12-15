package com.copyrightsuk.copyright.audit.infrastructure.repository;

import com.copyrightsuk.copyright.audit.infrastructure.persistence.AuditEntry;

public interface AuditRepository
    extends org.springframework.data.jpa.repository.JpaRepository<AuditEntry, String>,
        org.springframework.data.jpa.repository.JpaSpecificationExecutor<AuditEntry> {}
