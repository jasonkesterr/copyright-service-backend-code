package com.copyrightsuk.copyright.upload.infrastructure.repository;

import com.copyrightsuk.copyright.upload.infrastructure.persistence.UploadEntity;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface UploadRepository extends JpaRepository<UploadEntity, String> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select u from UploadEntity u where u.id=:id")
  Optional<UploadEntity> lock(String id);

  @Query(
      value =
          "select * from upload.upload_session where status='STAGED' and (verification_lease is"
              + " null or verification_lease < :now) order by created_at for update skip locked"
              + " limit 1",
      nativeQuery = true)
  Optional<UploadEntity> nextStaged(Instant now);

  List<UploadEntity> findByRegistrationIdAndTargetType(String registrationId, String targetType);

  List<UploadEntity> findTop50ByStatusAndExpiresAtBefore(String status, Instant time);
}
