package com.easadv.enterpriseorderplatform.orders.application;

import com.easadv.enterpriseorderplatform.audit.application.AuditEvent;
import com.easadv.enterpriseorderplatform.audit.application.AuditRecorder;
import com.easadv.enterpriseorderplatform.catalog.application.contract.OrderProductSnapshot;
import com.easadv.enterpriseorderplatform.catalog.application.contract.ProductOrderDirectory;
import com.easadv.enterpriseorderplatform.customers.application.contract.CustomerOrderDirectory;
import com.easadv.enterpriseorderplatform.customers.application.contract.OrderCustomerSnapshot;
import com.easadv.enterpriseorderplatform.identity.application.contract.CustomerIdentityLookup;
import com.easadv.enterpriseorderplatform.inventory.application.contract.OrderInventoryReservation;
import com.easadv.enterpriseorderplatform.inventory.application.contract.OrderInventoryReservationRelease;
import com.easadv.enterpriseorderplatform.orders.domain.OrderCancellationReason;
import com.easadv.enterpriseorderplatform.inventory.application.contract.OrderReservationLine;
import com.easadv.enterpriseorderplatform.orders.domain.FulfillmentMethod;
import com.easadv.enterpriseorderplatform.orders.domain.OrderLineSnapshot;
import com.easadv.enterpriseorderplatform.orders.domain.OrderStatus;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

@Service
public class OrderPlacementService {
    private static final String OPERATION = "CREATE_ORDER";
    private final OrderStore store;
    private final CustomerIdentityLookup identities;
    private final CustomerOrderDirectory customers;
    private final ProductOrderDirectory products;
    private final OrderInventoryReservation inventory;
    private final OrderInventoryReservationRelease inventoryRelease;
    private final AuditRecorder audit;
    private final ObjectMapper mapper;

    public OrderPlacementService(OrderStore store, CustomerIdentityLookup identities,
            CustomerOrderDirectory customers, ProductOrderDirectory products,
            OrderInventoryReservation inventory, OrderInventoryReservationRelease inventoryRelease,
            AuditRecorder audit, ObjectMapper mapper) {
        this.store = store;
        this.identities = identities;
        this.customers = customers;
        this.products = products;
        this.inventory = inventory;
        this.inventoryRelease = inventoryRelease;
        this.audit = audit;
        this.mapper = mapper;
    }

    @Transactional
    public String place(String issuer, String subject, String rawKey, PlaceOrderCommand command) {
        UUID customerId = identities.findCustomerId(issuer, subject).orElseThrow(OrderAccessDeniedException::new);
        String key = normalizeKey(rawKey);
        NormalizedRequest normalized = normalize(command);
        byte[] requestHash = hash(canonicalJson(customerId, normalized));
        UUID orderId = UUID.randomUUID();
        Instant now = Instant.now();

        if (!store.claimIdempotency(customerId, OPERATION, key, requestHash, orderId, now)) {
            IdempotencyReplay existing = store.findIdempotency(customerId, OPERATION, key)
                    .orElseThrow(() -> new IllegalStateException("Idempotency conflict winner was not found"));
            if (!MessageDigest.isEqual(requestHash, existing.requestHash())) {
                throw new OrderIdempotencyConflictException();
            }
            if (existing.responseStatus() == null || existing.responseBody() == null) {
                throw new IllegalStateException("Committed idempotency record has no response representation");
            }
            return existing.responseBody();
        }

        OrderCustomerSnapshot customer = customers.getOrderEligibleCustomer(customerId);
        List<OrderLineSnapshot> snapshots = new ArrayList<>();
        List<OrderReservationLine> reservationLines = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO.setScale(2);
        for (NormalizedLine line : normalized.lines()) {
            OrderProductSnapshot product = products.getOrderEligibleProduct(line.productId());
            OrderLineSnapshot snapshot = OrderLineSnapshot.create(product.productId(), product.sku(),
                    product.description(), line.quantity(), product.unitPrice(), product.currency());
            snapshots.add(snapshot);
            reservationLines.add(new OrderReservationLine(line.productId(), line.quantity()));
            total = total.add(snapshot.lineTotal());
            if (total.precision() > 19 || total.precision() - total.scale() > 17) {
                throw new ArithmeticException("Order total exceeds NUMERIC(19,2)");
            }
        }

        OrderAddressView address = addressView(normalized.address());
        store.saveOrder(new OrderHeaderData(orderId, customer.id(), customer.commercialName(),
                customer.taxIdentifier(), OrderStatus.CONFIRMED, normalized.fulfillmentMethod(),
                address, "BRL", total, now), snapshots);

        inventory.reserveForOrder(orderId, reservationLines);
        audit.record(new AuditEvent(issuer, subject, "ORDER_CREATED", "ORDER", orderId, now,
                "customerId=" + customer.id() + ";lineCount=" + snapshots.size()
                        + ";total=" + total.toPlainString() + ";currency=BRL"));

        OrderCreatedView response = new OrderCreatedView(orderId, customer.id(), customer.commercialName(),
                OrderStatus.CONFIRMED, normalized.fulfillmentMethod(), address, total.toPlainString(), "BRL", now.toString(),
                snapshots.stream().map(line -> new OrderLineView(line.productId(), line.sku(),
                        line.description(), line.quantity(), line.unitPrice().toPlainString(),
                        line.lineTotal().toPlainString(), line.currency())).toList());
        String body;
        try {
            body = mapper.writeValueAsString(response);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Could not serialize order response", exception);
        }
        store.completeIdempotency(customerId, OPERATION, key, 201, body);
        return body;
    }

    @Transactional(readOnly = true)
    public OrderPageView list(String issuer, String subject, boolean customerRole,
                              int page, int size, String sort, String direction) {
        validatePage(page, size);
        String normalizedSort = sort == null ? "createdAt" : sort;
        if (!Set.of("createdAt", "total", "status").contains(normalizedSort)) {
            throw new OrderPlacementException("Unsupported order sort field");
        }
        String normalizedDirection = direction == null ? "" : direction.toLowerCase(Locale.ROOT);
        if (!Set.of("asc", "desc").contains(normalizedDirection)) {
            throw new OrderPlacementException("Unsupported order sort direction");
        }
        UUID customerId = customerRole ? resolveCustomer(issuer, subject) : null;
        OrderPageData data = store.findPage(new OrderQuery(customerId, page, size,
                normalizedSort, normalizedDirection));
        return new OrderPageView(data.content().stream().map(item -> new OrderSummaryView(
                item.id(), item.status(), item.fulfillmentMethod(), item.total(), item.currency(),
                item.createdAt())).toList(), page, size, data.totalElements(), data.totalPages());
    }

    @Transactional(readOnly = true)
    public OrderDetailView get(String issuer, String subject, boolean customerRole, UUID orderId) {
        UUID customerId = customerRole ? resolveCustomer(issuer, subject) : null;
        OrderDetailData data = store.findDetail(orderId).orElseThrow(OrderNotFoundException::new);
        OrderHeaderData header = data.header();
        if (customerId != null && !customerId.equals(header.customerId())) {
            throw new OrderNotFoundException();
        }
        return new OrderDetailView(header.id(), header.customerId(), header.customerCommercialName(),
                header.status(), header.fulfillmentMethod(), header.deliveryAddress(),
                header.total().toPlainString(), header.currency(), header.createdAt(), data.lines());
    }

    @Transactional
    public void startProcessing(UUID orderId, String issuer, String subject, Instant startedAt) {
        store.findDetail(orderId).orElseThrow(OrderNotFoundException::new);
        boolean transitioned = store.startConfirmedOrder(orderId, issuer, subject, startedAt);
        if (!transitioned) throw new OrderLifecycleConflictException();
    }

    @Transactional(readOnly = true)
    public void assertCustomerOwnsOrder(UUID orderId, String issuer, String subject) {
        UUID customerId = resolveCustomer(issuer, subject);
        OrderDetailData detail = store.findDetail(orderId).orElseThrow(OrderNotFoundException::new);
        if (!customerId.equals(detail.header().customerId())) throw new OrderNotFoundException();
    }

    @Transactional
    public String completeProcessing(
            UUID orderId, Instant completedAt) {
        OrderDetailData detail = store.findDetail(orderId).orElseThrow(OrderNotFoundException::new);
        boolean transitioned = store.completeProcessingOrder(orderId, completedAt);
        if (!transitioned) throw new OrderLifecycleConflictException();
        return detail.header().fulfillmentMethod().name();
    }

    @Transactional
    public void cancel(String issuer, String subject, UUID orderId, boolean customerRole,
                       boolean administratorRole, OrderCancellationReason reason, String rawNote) {
        if (reason == null) throw new OrderPlacementException("Cancellation reason is required");
        String note = rawNote == null || rawNote.isBlank() ? null : rawNote.trim();
        if (note != null && note.length() > 500) {
            throw new OrderPlacementException("Cancellation note cannot exceed 500 characters");
        }
        if (!administratorRole && reason == OrderCancellationReason.ADMINISTRATIVE_CORRECTION) {
            throw new OrderCancellationNotPermittedException();
        }
        boolean customerActor = customerRole && !administratorRole;
        UUID customerId = null;
        if (customerActor) {
            if (reason != OrderCancellationReason.CUSTOMER_REQUEST) {
                throw new OrderCancellationNotPermittedException();
            }
            customerId = resolveCustomer(issuer, subject);
        }
        OrderDetailData detail = store.findDetail(orderId).orElseThrow(OrderNotFoundException::new);
        if (customerActor && !customerId.equals(detail.header().customerId())) {
            throw new OrderNotFoundException();
        }
        Instant now = Instant.now();
        boolean transitioned = store.cancelConfirmedOrder(orderId, reason.name(), note, issuer, subject, now);
        if (!transitioned) throw new OrderLifecycleConflictException();

        inventoryRelease.releaseOrderReservations(orderId);
        audit.record(new AuditEvent(issuer, subject, "ORDER_CANCELLED", "ORDER", orderId, now,
                "reason=" + reason.name()));
    }

    private UUID resolveCustomer(String issuer, String subject) {
        return identities.findCustomerId(issuer, subject).orElseThrow(OrderAccessDeniedException::new);
    }

    private NormalizedRequest normalize(PlaceOrderCommand request) {
        if (request == null || request.fulfillmentMethod() == null || request.lines() == null || request.lines().isEmpty()) {
            throw new OrderPlacementException("Order requires fulfillment method and at least one line");
        }
        Map<UUID, Long> unique = new TreeMap<>();
        for (OrderLineCommand line : request.lines()) {
            if (line == null || line.productId() == null || line.quantity() == null || line.quantity() <= 0) {
                throw new OrderPlacementException("Each order line requires a product and positive integer quantity");
            }
            if (unique.putIfAbsent(line.productId(), line.quantity()) != null) {
                throw new OrderPlacementException("Duplicate product IDs are not allowed");
            }
        }
        NormalizedAddress address;
        if (request.fulfillmentMethod() == FulfillmentMethod.CUSTOMER_COLLECTION) {
            address = NormalizedAddress.empty();
        } else {
            OrderDeliveryAddressCommand a = request.deliveryAddress();
            if (a == null) throw new OrderPlacementException("Direct delivery requires a complete address");
            address = new NormalizedAddress(required(a.postalCode()), required(a.street()), required(a.number()),
                    required(a.district()), required(a.city()), required(a.state()).toUpperCase(Locale.ROOT),
                    required(a.country()).toUpperCase(Locale.ROOT), optional(a.complement()), optional(a.recipient()));
            if (address.state().length() != 2 || address.country().length() != 2) {
                throw new OrderPlacementException("State and country must use two-character codes");
            }
        }
        return new NormalizedRequest(request.fulfillmentMethod(),
                unique.entrySet().stream().map(e -> new NormalizedLine(e.getKey(), e.getValue())).toList(), address);
    }

    private String canonicalJson(UUID customerId, NormalizedRequest request) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("version", 1);
        root.put("customerId", customerId.toString().toLowerCase(Locale.ROOT));
        root.put("operation", OPERATION);
        root.put("fulfillmentMethod", request.fulfillmentMethod().name());
        List<Map<String, Object>> lines = new ArrayList<>();
        for (NormalizedLine line : request.lines()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("productId", line.productId().toString().toLowerCase(Locale.ROOT));
            item.put("quantity", line.quantity());
            lines.add(item);
        }
        root.put("lines", lines);
        Map<String, Object> address = new LinkedHashMap<>();
        address.put("postalCode", request.address().postalCode());
        address.put("street", request.address().street());
        address.put("number", request.address().number());
        address.put("district", request.address().district());
        address.put("city", request.address().city());
        address.put("state", request.address().state());
        address.put("country", request.address().country());
        address.put("complement", request.address().complement());
        address.put("recipient", request.address().recipient());
        root.put("deliveryAddress", request.fulfillmentMethod() == FulfillmentMethod.DIRECT_DELIVERY ? address : null);
        try {
            return mapper.writeValueAsString(root);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Could not canonicalize request", exception);
        }
    }

    private byte[] hash(String canonical) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private String normalizeKey(String raw) {
        if (raw == null) throw new OrderPlacementException("Idempotency-Key is required");
        String key = raw.trim();
        if (!key.matches("[\\x20-\\x7E]{1,128}")) {
            throw new OrderPlacementException("Idempotency-Key must contain 1–128 printable ASCII characters");
        }
        return key;
    }

    private OrderAddressView addressView(NormalizedAddress address) {
        if (address.postalCode() == null) return null;
        return new OrderAddressView(address.postalCode(), address.street(), address.number(),
                address.district(), address.city(), address.state(), address.country(),
                address.complement(), address.recipient());
    }

    private String required(String value) {
        if (value == null || value.isBlank()) throw new OrderPlacementException("Direct-delivery address is incomplete");
        return value.trim();
    }
    private String optional(String value) { return value == null || value.isBlank() ? "" : value.trim(); }
    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw new OrderPlacementException("Invalid pagination parameters");
    }

    private record NormalizedLine(UUID productId, long quantity) {}
    private record NormalizedAddress(String postalCode, String street, String number, String district,
            String city, String state, String country, String complement, String recipient) {
        static NormalizedAddress empty() { return new NormalizedAddress(null, null, null, null, null, null, null, null, null); }
    }
    private record NormalizedRequest(FulfillmentMethod fulfillmentMethod, List<NormalizedLine> lines,
                                     NormalizedAddress address) {}
}
