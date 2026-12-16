package com.copyrightsuk.copyright.orders.infrastructure.repository;

import com.copyrightsuk.copyright.orders.infrastructure.persistence.OrderItemEntity;
import java.util.*;

public interface OrderItemRepository
    extends org.springframework.data.jpa.repository.JpaRepository<OrderItemEntity, String> {
  List<OrderItemEntity> findByOrderIdOrderByCreatedAtAsc(String orderId);
}
