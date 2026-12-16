package com.copyrightsuk.copyright.evidence.domain.repository;

public interface TimestampAuthority {
  byte[] timestamp(byte[] digest);
}
