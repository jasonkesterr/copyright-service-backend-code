package com.copyrightsuk.copyright.account.infrastructure.persistence;

import com.copyrightsuk.copyright.shared.utility.VersionedEntity;
import com.copyrightsuk.copyright.shared.validation.Address;
import jakarta.persistence.*;
import java.util.HashMap;
import java.util.Map;

@Entity
@Table(schema = "account", name = "account_profile")
public class ProfileEntity extends VersionedEntity {
  public String email;
  public boolean emailVerified;
  public String name;
  public String organization;
  public String phone;

  @ElementCollection
  @CollectionTable(
      schema = "account",
      name = "profile_address",
      joinColumns = @JoinColumn(name = "profile_id"))
  @MapKeyColumn(name = "purpose")
  public Map<String, Address> addresses = new HashMap<>();

  protected ProfileEntity() {}

  public ProfileEntity(String subject) {
    this.id = subject;
  }
}
