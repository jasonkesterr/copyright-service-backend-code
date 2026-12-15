package com.copyrightsuk.copyright.orders.infrastructure.repository;

import com.copyrightsuk.copyright.orders.infrastructure.persistence.OrderEntity;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface OrderRepository
    extends JpaRepository<OrderEntity, String>, JpaSpecificationExecutor<OrderEntity> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select o from OrderEntity o where o.id=:id")
  Optional<OrderEntity> lock(String id);

  Optional<OrderEntity> findByPaymentIntentId(String id);
}
