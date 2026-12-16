package com.copyrightsuk.copyright.duplicates.infrastructure.repository;

import com.copyrightsuk.copyright.duplicates.infrastructure.persistence.GrantEntity;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface GrantRepository extends JpaRepository<GrantEntity, String> {
  @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @Query("select g from GrantEntity g where g.id=:id")
  Optional<GrantEntity> lock(String id);

  List<GrantEntity> findByOrderIdAndOwnerId(String orderId, String ownerId);

  boolean existsByItemId(String itemId);
}
