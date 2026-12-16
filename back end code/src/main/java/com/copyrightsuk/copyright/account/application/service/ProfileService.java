package com.copyrightsuk.copyright.account.application.service;

import com.copyrightsuk.copyright.account.*;
import com.copyrightsuk.copyright.account.api.dto.request.AccountRequests.Edit;
import com.copyrightsuk.copyright.account.api.dto.response.AccountResponses.Profile;
import com.copyrightsuk.copyright.account.infrastructure.mapper.ProfileMapper;
import com.copyrightsuk.copyright.account.infrastructure.persistence.ProfileEntity;
import com.copyrightsuk.copyright.account.infrastructure.repository.ProfileRepository;
import com.copyrightsuk.copyright.audit.AuditApi;
import com.copyrightsuk.copyright.shared.config.BusinessPolicy;
import com.copyrightsuk.copyright.shared.exception.ApiException;
import com.copyrightsuk.copyright.shared.security.Actor;
import com.copyrightsuk.copyright.shared.security.SecretCipher;
import com.copyrightsuk.copyright.shared.validation.Address;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
@Transactional
public class ProfileService implements AccountApi {
  private final JdbcTemplate db;
  private final SecretCipher cipher;
  private final ObjectMapper json;
  private final ProfileRepository repository;
  private final BusinessPolicy policy;
  private final AuditApi audit;

  public ProfileService(
      @org.springframework.beans.factory.annotation.Qualifier("accountJdbc") JdbcTemplate db,
      SecretCipher cipher,
      ObjectMapper json,
      ProfileRepository repository,
      BusinessPolicy policy,
      AuditApi audit) {
    this.db = db;
    this.cipher = cipher;
    this.json = json;
    this.repository = repository;
    this.policy = policy;
    this.audit = audit;
  }

  @Override
  public void pendingAddress(String subject, Address address) {
    db.update(
        "insert into account.pending_address(subject,encrypted) values (?,?) on conflict do"
            + " nothing",
        subject,
        cipher.encrypt(json.writeValueAsString(address)));
  }

  @Scheduled(fixedDelay = 3600000)
  public void purgeExpired() {
    db.update("delete from account.pending_address where created_at < now()-interval '24 hours'");
  }

  private ProfileEntity firstProfile(String subject) {
    var profile = new ProfileEntity(subject);
    var pending =
        db.queryForList(
            "delete from account.pending_address where subject=?"
                + " and created_at >= now()-interval '24 hours' returning encrypted",
            String.class,
            subject);
    if (!pending.isEmpty()) {
      profile.addresses.put(
          "SHIPPING", json.readValue(cipher.decrypt(pending.getFirst()), Address.class));
    }
    return profile;
  }

  private ProfileEntity get(Actor actor) {
    actor.verified();
    var p = repository.findById(actor.id()).orElseGet(() -> firstProfile(actor.id()));
    p.email = actor.email();
    p.emailVerified = true;
    if (p.name == null) p.name = actor.name() == null ? "" : actor.name();
    return repository.save(p);
  }

  @Override
  public Profile profile(Actor actor) {
    return ProfileMapper.map(get(actor));
  }

  @Override
  public String etag(Actor actor) {
    return get(actor).etag();
  }

  @Override
  public Profile update(Actor actor, String etag, Edit request) {
    var p = get(actor);
    p.match(etag);
    if (request.name() != null) {
      if (request.name().isBlank()) throw ApiException.invalid("Name must not be blank");
      p.name = request.name().strip();
    }
    if (request.organization() != null) p.organization = request.organization();
    if (request.phone() != null) p.phone = request.phone();
    if (request.shippingAddress() != null) {
      request.shippingAddress().validate(policy.postalPatterns());
      p.addresses.put("SHIPPING", request.shippingAddress());
    }
    if (request.billingAddress() != null) {
      request.billingAddress().validate(policy.postalPatterns());
      p.addresses.put("BILLING", request.billingAddress());
    }
    repository.flush();
    audit.record(actor.id(), "PROFILE_UPDATED", actor.id(), "SUCCESS");
    return ProfileMapper.map(p);
  }

  @Override
  @Transactional(readOnly = true)
  public Profile internalProfile(String id) {
    return ProfileMapper.map(repository.findById(id).orElseThrow(ApiException::missing));
  }
}
