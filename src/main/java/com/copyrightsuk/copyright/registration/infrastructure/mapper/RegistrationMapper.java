package com.copyrightsuk.copyright.registration.infrastructure.mapper;

import com.copyrightsuk.copyright.registration.api.dto.response.RegistrationResponses.*;
import com.copyrightsuk.copyright.registration.infrastructure.persistence.*;
import java.util.*;

public final class RegistrationMapper {
  private RegistrationMapper() {}

  public static Version version(VersionEntity v) {
    return new Version(
        v.id(),
        v.versionNumber,
        v.status,
        v.revisionNotes,
        v.depositedAt,
        v.files.stream()
            .map(
                f ->
                    new WorkFile(
                        f.id(),
                        f.fileName(),
                        f.mimeType(),
                        f.byteSize(),
                        f.sha256(),
                        f.sha512(),
                        f.status()))
            .toList(),
        v.manifestSha256,
        v.manifestSha512,
        v.timestampTokenRef);
  }

  public static String certificate(RegistrationEntity r) {
    return r.certificates.stream()
        .filter(c -> c.status().equals("VALID"))
        .max(Comparator.comparing(Certificate::issuedAt))
        .map(Certificate::url)
        .orElse(null);
  }

  public static Summary summary(RegistrationEntity r, String status) {
    return new Summary(
        r.id(),
        r.referenceNumber,
        r.title,
        r.category,
        status,
        r.currentVersionNumber,
        r.originalRegisteredAt,
        r.expiresAt,
        status.equals("TRANSFERRED") ? null : certificate(r));
  }

  public static Detail detail(RegistrationEntity r, List<VersionEntity> versions) {
    return new Detail(
        r.id(),
        r.referenceNumber,
        r.title,
        r.category,
        r.status,
        r.currentVersionNumber,
        r.originalRegisteredAt,
        r.expiresAt,
        certificate(r),
        r.description,
        r.creationDate,
        List.copyOf(r.authors),
        versions.stream().map(RegistrationMapper::version).toList(),
        List.copyOf(r.certificates),
        List.copyOf(r.transferHistory),
        r.etag());
  }
}
