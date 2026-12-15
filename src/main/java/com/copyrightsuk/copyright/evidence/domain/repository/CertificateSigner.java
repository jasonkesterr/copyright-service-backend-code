package com.copyrightsuk.copyright.evidence.domain.repository;

public interface CertificateSigner {
  byte[] sign(byte[] pdf);
}
