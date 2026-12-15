package com.copyrightsuk.copyright.duplicates.infrastructure.repository;

import com.copyrightsuk.copyright.duplicates.infrastructure.persistence.ClaimEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClaimRepository extends JpaRepository<ClaimEntity, String> {
  Optional<ClaimEntity> findFirstByGrantIdAndBindingAndConsumedAtIsNullOrderByCreatedAtAsc(
      String grantId, String binding);
}
