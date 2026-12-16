package com.copyrightsuk.copyright.registration.infrastructure.repository;

import com.copyrightsuk.copyright.registration.infrastructure.persistence.RegistrationEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;

public interface RegistrationRepository
    extends JpaRepository<RegistrationEntity, String>,
        JpaSpecificationExecutor<RegistrationEntity> {
  @Modifying
  @Query(
      "update RegistrationEntity r set r.status='EXPIRED',r.revision=r.revision+1 where r.status in"
          + " ('ACTIVE','EXPIRING_SOON') and r.expiresAt<=:now and r.frozenBy is null and"
          + " r.transferId is null")
  int expire(java.time.Instant now);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select r from RegistrationEntity r where r.id=:id")
  Optional<RegistrationEntity> lock(String id);
}
