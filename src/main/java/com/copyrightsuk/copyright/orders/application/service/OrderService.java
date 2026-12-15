package com.copyrightsuk.copyright.orders.application.service;

import com.copyrightsuk.copyright.audit.AuditApi;
import com.copyrightsuk.copyright.checkout.CheckoutApi;
import com.copyrightsuk.copyright.checkout.api.dto.request.CheckoutRequests.ItemType;
import com.copyrightsuk.copyright.orders.*;
import com.copyrightsuk.copyright.orders.api.dto.request.OrderRequests.*;
import com.copyrightsuk.copyright.orders.api.dto.response.OrderResponses.*;
import com.copyrightsuk.copyright.orders.infrastructure.mapper.OrderMapper;
import com.copyrightsuk.copyright.orders.infrastructure.persistence.*;
import com.copyrightsuk.copyright.orders.infrastructure.repository.*;
import com.copyrightsuk.copyright.registration.RegistrationApi;
import com.copyrightsuk.copyright.shared.config.BusinessPolicy;
import com.copyrightsuk.copyright.shared.exception.ApiException;
import com.copyrightsuk.copyright.shared.security.Actor;
import com.copyrightsuk.copyright.shared.utility.*;
import com.copyrightsuk.copyright.transfer.TransferApi;
import com.copyrightsuk.copyright.upload.UploadApi;
import java.time.*;
import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class OrderService implements OrdersApi {
  private final OrderRepository repository;
  private final OrderItemRepository items;
  private final CheckoutApi checkout;
  private final RegistrationApi registrations;
  private final UploadApi uploads;
  private final TransferApi transfers;
  private final PaymentGateway gateway;
  private final BusinessPolicy policy;
  private final AuditApi audit;
  private final DurableJobs jobs;
  private final Clock clock;
  private final ApplicationEventPublisher events;

  public OrderService(
      OrderRepository repository,
      OrderItemRepository items,
      CheckoutApi checkout,
      RegistrationApi registrations,
      UploadApi uploads,
      TransferApi transfers,
      PaymentGateway gateway,
      BusinessPolicy policy,
      AuditApi audit,
      DurableJobs jobs,
      Clock clock,
      ApplicationEventPublisher events) {
    this.events = events;
    this.repository = repository;
    this.items = items;
    this.checkout = checkout;
    this.registrations = registrations;
    this.uploads = uploads;
    this.transfers = transfers;
    this.gateway = gateway;
    this.policy = policy;
    this.audit = audit;
    this.jobs = jobs;
    this.clock = clock;
  }

  private OrderEntity get(String id) {
    return repository.lock(id).orElseThrow(ApiException::missing);
  }

  private OrderEntity own(String owner, String id) {
    var o = get(id);
    if (!o.ownerId.equals(owner)) throw ApiException.missing();
    return o;
  }

  @Override
  public Created create(String owner, Create r) {
    if (!r.declarationAccepted() || !policy.declarationVersion().equals(r.declarationVersion()))
      throw ApiException.invalid("Accept the current declaration version");
    if (r.shippingAddress() != null) r.shippingAddress().validate(policy.postalPatterns());
    var cart =
        checkout.validateQuote(
            owner,
            r.quoteId(),
            r.items(),
            r.shippingAddress() == null ? null : r.shippingAddress().countryCode());
    if (cart.physical() && r.shippingAddress() == null)
      throw ApiException.invalid("Shipping address is required");
    var order = new OrderEntity();
    order.ownerId = owner;
    order.orderNumber = "ORD-" + order.id();
    order.subtotalPence = cart.subtotalPence();
    order.shippingPence = cart.shippingPence();
    order.taxPence = cart.taxPence();
    order.totalPence = cart.totalPence();
    order.shippingAddress = r.shippingAddress();
    order.declarationVersion = r.declarationVersion();
    order.declarationAcceptedAt = clock.instant();
    repository.save(order);
    var frozen = new HashSet<String>();
    for (var line : cart.lines()) {
      var source = line.item();
      var item = new OrderItemEntity();
      item.orderId = order.id();
      item.itemType = source.itemType();
      item.registrationId = source.registrationId();
      item.versionId = source.versionId();
      item.termYears = source.termYears();
      item.extensionYears = source.extensionYears();
      item.quantity = source.quantity();
      item.transferId = source.transferId();
      item.unitPricePence = line.unitPricePence();
      item.taxPence = line.taxPence();
      if (Set.of(ItemType.NEW_REGISTRATION, ItemType.REGISTRATION_UPDATE).contains(item.itemType))
        item.files = new ArrayList<>(uploads.readyFiles(owner, item.versionId));
      if (item.itemType.name().startsWith("DUPLICATE_"))
        item.files = new ArrayList<>(registrations.files(owner, item.versionId));
      items.save(item);
    }
    for (var line : cart.lines()) {
      var i = line.item();
      if (i.itemType() == ItemType.STANDARD_TRANSFER) {
        transfers.reserveOrder(owner, i.transferId(), order.id());
        continue;
      }
      if (frozen.add(i.registrationId())) {
        var version =
            cart.lines().stream()
                .map(CheckoutApi.PricedLine::item)
                .filter(
                    v ->
                        v.registrationId().equals(i.registrationId())
                            && Set.of(ItemType.NEW_REGISTRATION, ItemType.REGISTRATION_UPDATE)
                                .contains(v.itemType()))
                .map(v -> v.versionId())
                .findFirst()
                .orElse(null);
        registrations.freeze(owner, i.registrationId(), version, order.id());
      }
    }
    jobs.enqueue("PREPARE_PAYMENT", "prepare-payment:" + order.id(), Map.of("orderId", order.id()));
    audit.record(owner, "ORDER_CREATED", order.id(), "SUCCESS");
    return new Created(order.id(), order.orderNumber, order.status, order.totalPence, "GBP", null);
  }

  @Override
  public Detail detail(String owner, String id) {
    var o = own(owner, id);
    return OrderMapper.detail(o, items.findByOrderIdOrderByCreatedAtAsc(id));
  }

  @Override
  @Transactional(readOnly = true)
  public PageResponse<Summary> list(
      String owner, String status, int page, int size, String sort, boolean admin) {
    if (status != null
        && !Set.of(
                "PENDING_PAYMENT",
                "PAID_PENDING_PROCESSING",
                "PAID_PENDING_FULFILLMENT",
                "PARTIALLY_FULFILLED",
                "DISPATCHED",
                "COMPLETED",
                "FAILED",
                "CANCELLED",
                "REFUND_PENDING",
                "REFUNDED")
            .contains(status))
      throw new ApiException(400, "INVALID_STATUS", "Unknown order status");
    return PageResponse.from(
        repository.findAll(
            (root, q, cb) -> {
              var p = new ArrayList<jakarta.persistence.criteria.Predicate>();
              if (!admin) p.add(cb.equal(root.get("ownerId"), owner));
              if (status != null) p.add(cb.equal(root.get("status"), status));
              return cb.and(p.toArray(jakarta.persistence.criteria.Predicate[]::new));
            },
            PageResponse.pageable(page, size, sort, Set.of("createdAt", "totalPence", "status"))),
        OrderMapper::summary);
  }

  private PaymentGateway.Intent ensureIntent(OrderEntity o) {
    if (!o.status.equals("PENDING_PAYMENT"))
      throw ApiException.conflict("Order is not awaiting payment");
    var intent =
        o.paymentIntentId == null
            ? gateway.create(o.id(), o.ownerId, o.totalPence)
            : gateway.retrieve(o.paymentIntentId);
    verify(o, intent);
    events.publishEvent(
        new OrderEvents.Intent(
            intent.id(),
            o.id(),
            o.totalPence,
            intent.status(),
            o.paymentIntentId == null ? "CREATE" : "RETRIEVE",
            null));
    o.paymentIntentId = intent.id();
    return intent;
  }

  private void verify(OrderEntity o, PaymentGateway.Intent i) {
    if (!o.id().equals(i.orderId())
        || !o.ownerId.equals(i.ownerId())
        || o.totalPence != i.amount()
        || !"gbp".equalsIgnoreCase(i.currency())
        || o.paymentIntentId != null && !o.paymentIntentId.equals(i.id()))
      throw ApiException.conflict("Payment does not match frozen order");
  }

  @Override
  public void preparePayment(String id) {
    var o = get(id);
    if (o.status.equals("PENDING_PAYMENT")) ensureIntent(o);
  }

  @Override
  public Retried retry(String owner, String id) {
    var o = own(owner, id);
    if (o.settledAt != null) return new Retried(id, o.status, null);
    var intent = ensureIntent(o);
    if (intent.status().equals("succeeded")) {
      settle(intent);
      return new Retried(id, o.status, null);
    }
    if (intent.status().equals("canceled"))
      throw ApiException.conflict("Payment was cancelled; create a new order");
    return new Retried(id, o.status, intent.clientSecret());
  }

  @Override
  public Result cancel(String owner, String id, Cancel r) {
    var o = own(owner, id);
    if (!o.status.equals("PENDING_PAYMENT"))
      throw ApiException.conflict("Only unpaid orders can be cancelled");
    if (o.paymentIntentId != null) {
      var intent = gateway.retrieve(o.paymentIntentId);
      verify(o, intent);
      if (intent.status().equals("succeeded") || intent.status().equals("processing"))
        throw ApiException.conflict("Payment has settled or is processing");
      var cancelled = gateway.cancel(o.paymentIntentId, "cancel:" + id);
      verify(o, cancelled);
      events.publishEvent(
          new OrderEvents.Intent(
              cancelled.id(), id, o.totalPence, cancelled.status(), "CANCEL", null));
      if (!cancelled.status().equals("canceled"))
        throw ApiException.conflict("Payment could not be cancelled");
    }
    o.status = "CANCELLED";
    o.paymentStatus = "CANCELLED";
    for (var item : items.findByOrderIdOrderByCreatedAtAsc(id)) {
      item.status = "CANCELLED";
      if (item.itemType == ItemType.STANDARD_TRANSFER)
        transfers.unpaidCancelled(item.transferId, id);
      else registrations.unfreeze(item.registrationId, id);
    }
    audit.record(owner, "ORDER_CANCELLED", id, "SUCCESS");
    return new Result(id, o.status);
  }

  @Override
  public void reconcile(String id) {
    var o = get(id);
    if (o.paymentIntentId == null) {
      if (o.status.equals("PENDING_PAYMENT")) ensureIntent(o);
      else return;
    }
    var intent = gateway.retrieve(o.paymentIntentId);
    verify(o, intent);
    if (intent.status().equals("succeeded")) settle(intent);
  }

  @Override
  public void settle(PaymentGateway.Intent intent) {
    var o = get(intent.orderId());
    if (o.paymentIntentId == null)
      throw ApiException.conflict("Order payment intent is not yet available");
    verify(o, intent);
    if (!intent.status().equals("succeeded")) return;
    if (o.settledAt != null) return;
    if (!o.status.equals("PENDING_PAYMENT"))
      throw ApiException.conflict("Settlement conflicts with order state");
    o.paymentIntentId = intent.id();
    o.settledAt = clock.instant();
    events.publishEvent(
        new OrderEvents.Intent(
            intent.id(), o.id(), o.totalPence, intent.status(), "SETTLE", o.settledAt));
    o.paymentStatus = "PAID";
    o.status = "PAID_PENDING_PROCESSING";
    for (var i : items.findByOrderIdOrderByCreatedAtAsc(o.id())) {
      switch (i.itemType) {
        case NEW_REGISTRATION, REGISTRATION_UPDATE -> {
          registrations.beginProcessing(i.registrationId, i.versionId, o.id());
          i.status = "PROCESSING";
          jobs.enqueue(
              "SEAL_VERSION", "seal:" + i.id(), Map.of("orderId", o.id(), "itemId", i.id()));
        }
        case RENEWAL -> {
          registrations.extend(i.registrationId, i.id(), i.extensionYears);
          i.status = "COMPLETED";
        }
        case STANDARD_TRANSFER -> {
          transfers.paid(i.transferId, o.id());
          i.status = "COMPLETED";
        }
        case DUPLICATE_WORK_DIGITAL -> {
          i.status = "PROCESSING";
          jobs.enqueue(
              "CREATE_DUPLICATE_GRANT",
              "grant:" + i.id(),
              Map.of("orderId", o.id(), "itemId", i.id()));
        }
        default -> i.status = "PENDING_FULFILLMENT";
      }
    }
    aggregate(o);
    audit.record(o.ownerId, "PAYMENT_SETTLED", o.id(), "SUCCESS");
  }

  private void aggregate(OrderEntity o) {
    var all = items.findByOrderIdOrderByCreatedAtAsc(o.id());
    if (all.stream().anyMatch(i -> i.status.equals("PROCESSING"))) {
      o.status = "PAID_PENDING_PROCESSING";
      return;
    }
    if (all.stream().anyMatch(i -> i.status.equals("PENDING_FULFILLMENT")))
      o.status =
          all.stream().anyMatch(i -> i.status.equals("DISPATCHED"))
              ? "PARTIALLY_FULFILLED"
              : "PAID_PENDING_FULFILLMENT";
    else
      o.status =
          all.stream().anyMatch(i -> i.status.equals("DISPATCHED")) ? "DISPATCHED" : "COMPLETED";
    for (var i : all)
      if (i.itemType != ItemType.STANDARD_TRANSFER)
        registrations.unfreeze(i.registrationId, o.id());
  }

  @Override
  public void itemCompleted(String order, String item) {
    var o = get(order);
    var i = items.findById(item).orElseThrow(ApiException::missing);
    if (!order.equals(i.orderId)) throw ApiException.missing();
    if (i.status.equals("COMPLETED")) return;
    if (o.settledAt == null || !i.status.equals("PROCESSING"))
      throw ApiException.conflict("Item is not awaiting processing");
    i.status = "COMPLETED";
    aggregate(o);
  }

  @Override
  public List<ProcessingItem> processing(String order) {
    var o = get(order);
    if (o.settledAt == null) throw ApiException.conflict("Order is not settled");
    return items.findByOrderIdOrderByCreatedAtAsc(order).stream()
        .map(
            i ->
                new ProcessingItem(
                    i.id(),
                    order,
                    o.ownerId,
                    i.itemType.name(),
                    i.registrationId,
                    i.versionId,
                    i.termYears,
                    i.extensionYears,
                    i.quantity,
                    i.status,
                    List.copyOf(i.files)))
        .toList();
  }

  @Override
  public byte[] receipt(String owner, String id) {
    var o = own(owner, id);
    if (o.settledAt == null) throw ApiException.conflict("Receipt is available after settlement");
    var text = new ArrayList<String>();
    text.add("Order: " + o.orderNumber);
    text.add("Paid at: " + o.settledAt);
    for (var i : items.findByOrderIdOrderByCreatedAtAsc(id))
      text.add(
          i.itemType
              + " x "
              + i.quantity
              + " : GBP "
              + java.math.BigDecimal.valueOf(i.unitPricePence * i.quantity, 2));
    text.add("Subtotal: GBP " + java.math.BigDecimal.valueOf(o.subtotalPence, 2));
    text.add("Shipping: GBP " + java.math.BigDecimal.valueOf(o.shippingPence, 2));
    text.add("Tax: GBP " + java.math.BigDecimal.valueOf(o.taxPence, 2));
    text.add("Total: GBP " + java.math.BigDecimal.valueOf(o.totalPence, 2));
    return PdfDocuments.create("Copyrights UK payment receipt", text);
  }

  @Override
  public Dispatched dispatch(Actor actor, String id, String etag, Dispatch r) {
    actor.role("FULFILLMENT_OPS");
    actor.stepUp(clock, Duration.ofMinutes(10));
    var o = get(id);
    o.match(etag);
    if (o.settledAt == null
        || !Set.of("PAID_PENDING_FULFILLMENT", "PARTIALLY_FULFILLED").contains(o.status))
      throw ApiException.conflict("Order is not ready for physical dispatch");
    if (r.dispatchedAt() != null && r.dispatchedAt().isAfter(clock.instant()))
      throw ApiException.invalid("Dispatch time cannot be in the future");
    var physical =
        items.findByOrderIdOrderByCreatedAtAsc(id).stream()
            .filter(i -> i.itemType.physical() && i.status.equals("PENDING_FULFILLMENT"))
            .toList();
    if (physical.isEmpty()) throw ApiException.conflict("No physical items await dispatch");
    for (var i : physical) {
      i.status = "DISPATCHED";
      i.trackingNumber = r.trackingNumber();
    }
    o.courier = r.courier();
    o.trackingNumber = r.trackingNumber();
    o.dispatchedAt = r.dispatchedAt() == null ? clock.instant() : r.dispatchedAt();
    o.verificationRef = r.verificationRef();
    events.publishEvent(
        new OrderEvents.Dispatch(
            id,
            o.courier,
            o.trackingNumber,
            o.dispatchedAt,
            o.verificationRef,
            actor.id(),
            physical.stream().map(OrderItemEntity::id).toList()));
    aggregate(o);
    jobs.enqueue(
        "DISPATCH_NOTIFICATION",
        "order-dispatched:" + id,
        Map.of("orderId", id, "ownerId", o.ownerId));
    audit.record(actor.id(), "ORDER_DISPATCHED", id, "SUCCESS");
    return new Dispatched(id, o.status, o.trackingNumber);
  }

  @Override
  public String etag(String owner, String id, boolean admin) {
    return (admin ? get(id) : own(owner, id)).etag();
  }

  @Override
  public String reconcileJob(Actor actor, String id, String reason) {
    actor.role("PAYMENT_ADMIN");
    actor.stepUp(clock, Duration.ofMinutes(10));
    get(id);
    String job =
        jobs.enqueue(
            "RECONCILE_PAYMENT",
            "reconcile:" + id + ":" + UUID.randomUUID(),
            Map.of("orderId", id));
    audit.record(actor.id(), "RECONCILIATION_REQUESTED", id, "QUEUED");
    return job;
  }

  @Override
  public void refundTransfer(String id, String transfer) {
    var o = get(id);
    var lines = items.findByOrderIdOrderByCreatedAtAsc(id);
    var item =
        lines.stream()
            .filter(i -> transfer.equals(i.transferId))
            .findFirst()
            .orElseThrow(ApiException::missing);
    if (item.status.equals("REFUNDED")) return;
    if (o.settledAt == null || o.paymentIntentId == null)
      throw ApiException.conflict("No settled payment to refund");
    long amount =
        Math.addExact(Math.multiplyExact(item.unitPricePence, item.quantity), item.taxPence);
    var refund = gateway.refund(o.paymentIntentId, amount, "refund-transfer:" + transfer);
    events.publishEvent(new OrderEvents.Refund(refund, o.paymentIntentId, amount));
    item.status = "REFUNDED";
    o.status =
        lines.stream().allMatch(i -> i.status.equals("REFUNDED")) ? "REFUNDED" : "REFUND_PENDING";
    audit.record(null, "TRANSFER_REFUNDED", transfer, "SUCCESS");
  }
}
