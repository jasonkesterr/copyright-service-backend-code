package com.copyrightsuk.copyright.checkout.application.service;

import com.copyrightsuk.copyright.checkout.*;
import com.copyrightsuk.copyright.checkout.api.dto.request.CheckoutRequests.*;
import com.copyrightsuk.copyright.checkout.api.dto.response.CheckoutResponses.Quote;
import com.copyrightsuk.copyright.checkout.domain.model.Pricing;
import com.copyrightsuk.copyright.checkout.infrastructure.persistence.QuoteEntity;
import com.copyrightsuk.copyright.checkout.infrastructure.repository.QuoteRepository;
import com.copyrightsuk.copyright.registration.RegistrationApi;
import com.copyrightsuk.copyright.shared.config.BusinessPolicy;
import com.copyrightsuk.copyright.shared.exception.ApiException;
import com.copyrightsuk.copyright.upload.UploadApi;
import java.time.Clock;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CheckoutService implements CheckoutApi {
  private final RegistrationApi registrations;
  private final UploadApi uploads;
  private final QuoteRepository quotes;
  private final BusinessPolicy policy;
  private final Clock clock;

  public CheckoutService(
      RegistrationApi registrations,
      UploadApi uploads,
      QuoteRepository quotes,
      BusinessPolicy policy,
      Clock clock) {
    this.registrations = registrations;
    this.uploads = uploads;
    this.quotes = quotes;
    this.policy = policy;
    this.clock = clock;
  }

  private void term(Integer years) {
    if (years == null || (years != 5 && years != 10))
      throw ApiException.invalid("Term must be 5 or 10 years");
  }

  @Override
  public PricedCart price(String owner, List<CartItem> items, String country) {
    if (items == null || items.isEmpty() || items.size() > 100)
      throw ApiException.invalid("Basket must contain 1 to 100 items");
    var lines = new ArrayList<PricedLine>();
    long subtotal = 0, tax = 0;
    boolean physical = false;
    Set<String> unique = new HashSet<>(), mutations = new HashSet<>();
    for (var i : items) {
      if (i.itemType() == null
          || i.quantity() < 1
          || i.quantity() > 100
          || (!i.itemType().physical() && i.quantity() != 1))
        throw ApiException.invalid("Invalid product quantity");
      if (i.termYears() != null && i.itemType() != ItemType.NEW_REGISTRATION
          || i.extensionYears() != null && i.itemType() != ItemType.RENEWAL
          || i.transferId() != null && i.itemType() != ItemType.STANDARD_TRANSFER)
        throw ApiException.invalid("Item contains options for a different product");
      if (!unique.add(i.itemType() + ":" + i.registrationId() + ":" + i.versionId()))
        throw ApiException.invalid("Combine duplicate basket lines");
      var r = registrations.snapshot(owner, i.registrationId());
      if (r.frozenBy() != null) throw ApiException.conflict("Registration is already in checkout");
      if (r.transferId() != null && i.itemType() != ItemType.STANDARD_TRANSFER)
        throw ApiException.conflict("Registration has a pending transfer");
      String sku = i.itemType().name();
      String version = i.versionId();
      switch (i.itemType()) {
        case NEW_REGISTRATION -> {
          term(i.termYears());
          if (!r.status().equals("DRAFT") || version == null)
            throw ApiException.conflict("New registration requires its draft version");
          var t = registrations.target(owner, version, true);
          if (!t.registrationId().equals(r.id())) throw ApiException.missing();
          uploads.readyFiles(owner, version);
          sku += "_" + i.termYears();
          if (!mutations.add(r.id()))
            throw ApiException.invalid("Conflicting registration operations in basket");
        }
        case REGISTRATION_UPDATE -> {
          if (!r.status().equals("ACTIVE") || version == null)
            throw ApiException.conflict("Update requires an active registration and draft version");
          var t = registrations.target(owner, version, true);
          if (!t.registrationId().equals(r.id())) throw ApiException.missing();
          uploads.readyFiles(owner, version);
          if (!mutations.add(r.id()))
            throw ApiException.invalid("Conflicting registration operations in basket");
        }
        case RENEWAL -> {
          term(i.extensionYears());
          registrations.renewal(owner, r.id(), i.extensionYears());
          sku += "_" + i.extensionYears();
          if (!mutations.add(r.id()))
            throw ApiException.invalid("Conflicting registration operations in basket");
        }
        case STANDARD_TRANSFER -> {
          if (i.transferId() == null
              || !i.transferId().equals(r.transferId())
              || !r.status().equals("TRANSFER_PENDING"))
            throw ApiException.conflict("Transfer does not match registration");
          if (!mutations.add(r.id()))
            throw ApiException.invalid("Conflicting registration operations in basket");
        }
        case DUPLICATE_WORK_DIGITAL, DUPLICATE_WORK_CD, DUPLICATE_WORK_USB -> {
          if (version == null) version = r.currentVersionId();
          var v = registrations.version(owner, r.id(), version);
          if (!v.status().equals("SEALED"))
            throw ApiException.conflict("Duplicate copies require sealed evidence");
        }
        case PAPER_CERTIFICATE, NOTICE_LABELS_SHEET -> {
          boolean pending =
              items.stream()
                  .anyMatch(
                      other ->
                          other.registrationId().equals(r.id())
                              && Set.of(ItemType.NEW_REGISTRATION, ItemType.REGISTRATION_UPDATE)
                                  .contains(other.itemType()));
          if (!pending && !Set.of("ACTIVE", "EXPIRING_SOON", "EXPIRED").contains(r.status()))
            throw ApiException.conflict(
                "Physical product requires completed registration or matching registration item");
        }
      }
      if (i.itemType() != ItemType.NEW_REGISTRATION && i.termYears() != null
          || i.itemType() != ItemType.RENEWAL && i.extensionYears() != null
          || i.itemType() != ItemType.STANDARD_TRANSFER && i.transferId() != null)
        throw ApiException.invalid("Unexpected product-specific fields");
      long unit = policy.price(sku),
          line = Pricing.multiply(unit, i.quantity()),
          vat = Pricing.tax(line, policy.taxBasisPoints());
      subtotal = Pricing.add(subtotal, line);
      tax = Pricing.add(tax, vat);
      physical |= i.itemType().physical();
      lines.add(
          new PricedLine(
              new CartItem(
                  i.itemType(),
                  i.registrationId(),
                  version,
                  i.termYears(),
                  i.extensionYears(),
                  i.quantity(),
                  i.transferId()),
              unit,
              vat));
    }
    long shipping = 0;
    if (physical) {
      if (country == null || !policy.delivery().containsKey(country))
        throw ApiException.invalid("A supported shipping country is required");
      shipping = policy.delivery().get(country);
      tax = Pricing.add(tax, Pricing.tax(shipping, policy.taxBasisPoints()));
    }
    return new PricedCart(
        List.copyOf(lines),
        subtotal,
        shipping,
        tax,
        Pricing.add(Pricing.add(subtotal, shipping), tax),
        physical,
        physical ? country : null);
  }

  @Override
  public Quote quote(String owner, List<CartItem> items, String country) {
    var cart = price(owner, items, country);
    var q = new QuoteEntity();
    q.ownerId = owner;
    q.expiresAt = clock.instant().plus(policy.quoteValidity());
    q.snapshot = cart;
    for (var priced : cart.lines()) {
      var item = priced.item();
      q.lines.add(
          new QuoteEntity.Line(
              item.itemType().name(),
              item.registrationId(),
              item.versionId(),
              item.transferId(),
              item.quantity(),
              item.termYears(),
              item.extensionYears(),
              priced.unitPricePence(),
              priced.taxPence()));
    }
    quotes.save(q);
    return new Quote(
        cart.subtotalPence(),
        cart.shippingPence(),
        cart.taxPence(),
        cart.totalPence(),
        "GBP",
        cart.physical(),
        q.id(),
        q.expiresAt);
  }

  @Override
  public PricedCart validateQuote(String owner, String id, List<CartItem> items, String country) {
    var current = price(owner, items, country);
    if (id == null) return current;
    var q = quotes.findById(id).orElseThrow(ApiException::missing);
    if (!owner.equals(q.ownerId)) throw ApiException.missing();
    if (!q.expiresAt.isAfter(clock.instant())) throw ApiException.conflict("Quote has expired");
    if (!q.snapshot.equals(current))
      throw ApiException.conflict("Basket or price changed; obtain a new quote");
    return q.snapshot;
  }
}
