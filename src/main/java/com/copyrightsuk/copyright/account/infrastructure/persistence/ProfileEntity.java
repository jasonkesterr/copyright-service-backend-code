package com.copyrightsuk.copyright.account.infrastructure.persistence;

import com.copyrightsuk.copyright.shared.utility.VersionedEntity;
import com.copyrightsuk.copyright.shared.validation.Address;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "account_profile")
public class ProfileEntity extends VersionedEntity {
  public String email;
  public boolean emailVerified;
  public String name;
  public String organization;
  public String phone;

  @JdbcTypeCode(SqlTypes.JSON)
  public Address shippingAddress;

  @JdbcTypeCode(SqlTypes.JSON)
  public Address billingAddress;

  protected ProfileEntity() {}

  public ProfileEntity(String subject) {
    this.id = subject;
  }
}
