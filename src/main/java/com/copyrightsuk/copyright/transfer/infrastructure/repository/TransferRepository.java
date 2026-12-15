package com.copyrightsuk.copyright.transfer.infrastructure.repository;

import com.copyrightsuk.copyright.transfer.infrastructure.persistence.TransferEntity;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface TransferRepository
    extends JpaRepository<TransferEntity, String>, JpaSpecificationExecutor<TransferEntity> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select t from TransferEntity t where t.id=:id")
  Optional<TransferEntity> lock(String id);
}
