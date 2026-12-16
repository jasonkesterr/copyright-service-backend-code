package com.copyrightsuk.copyright.registration.infrastructure.repository;

import com.copyrightsuk.copyright.registration.infrastructure.persistence.VersionEntity;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface VersionRepository extends JpaRepository<VersionEntity, String> {
  List<VersionEntity> findByRegistrationIdOrderByVersionNumber(String registrationId);

  Optional<VersionEntity> findByRegistrationIdAndVersionNumber(
      String registrationId, int versionNumber);
}
