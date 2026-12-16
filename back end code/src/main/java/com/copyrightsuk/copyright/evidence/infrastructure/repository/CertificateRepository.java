package com.copyrightsuk.copyright.evidence.infrastructure.repository;

import com.copyrightsuk.copyright.evidence.infrastructure.persistence.CertificateEntity;
import java.util.*;

public interface CertificateRepository
    extends org.springframework.data.jpa.repository.JpaRepository<CertificateEntity, String> {
  List<CertificateEntity> findByRegistrationId(String registrationId);

  Optional<CertificateEntity> findByScopeKey(String key);

  Optional<CertificateEntity> findByCode(String code);

  Optional<CertificateEntity> findFirstByRegistrationIdAndOwnerIdAndStatusOrderByIssuedAtDesc(
      String registrationId, String ownerId, String status);

  Optional<CertificateEntity>
      findFirstByRegistrationIdAndOwnerIdAndVersionNumberAndStatusOrderByIssuedAtDesc(
          String registrationId, String ownerId, int versionNumber, String status);
}
