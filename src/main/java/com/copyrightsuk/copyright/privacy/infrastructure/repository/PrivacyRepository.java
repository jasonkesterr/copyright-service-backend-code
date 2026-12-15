package com.copyrightsuk.copyright.privacy.infrastructure.repository;

import com.copyrightsuk.copyright.privacy.infrastructure.persistence.PrivacyRequestEntity;
import org.springframework.data.jpa.repository.*;

public interface PrivacyRepository extends JpaRepository<PrivacyRequestEntity, String> {
  boolean existsByOwnerIdAndKindAndStatus(String ownerId, String kind, String status);

  @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @Query("select p from PrivacyRequestEntity p where p.id=:id")
  java.util.Optional<PrivacyRequestEntity> lock(String id);
}
