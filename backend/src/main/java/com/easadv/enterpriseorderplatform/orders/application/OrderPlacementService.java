package com.easadv.enterpriseorderplatform.orders.application;

import com.easadv.enterpriseorderplatform.audit.application.AuditEvent;
import com.easadv.enterpriseorderplatform.audit.application.AuditRecorder;
import com.easadv.enterpriseorderplatform.catalog.application.contract.OrderProductSnapshot;
import com.easadv.enterpriseorderplatform.catalog.application.contract.ProductOrderDirectory;
import com.easadv.enterpriseorderplatform.customers.application.contract.CustomerOrderDirectory;
import com.easadv.enterpriseorderplatform.customers.application.contract.OrderCustomerSnapshot;
import com.easadv.enterpriseorderplatform.catalog.application.contract.OrderProductUnavailableException;
import com.easadv.enterpriseorderplatform.identity.application.contract.CustomerIdentityLookup;
import com.easadv.enterpriseorderplatform.inventory.application.contract.OrderInventoryReservation;
import com.easadv.enterpriseorderplatform.inventory.application.contract.OrderReservationLine;
import com.easadv.enterpriseorderplatform.orders.domain.FulfillmentMethod;
import com.easadv.enterpriseorderplatform.orders.domain.OrderLineSnapshot;
import com.easadv.enterpriseorderplatform.orders.domain.OrderStatus;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;

@Service
public class OrderPlacementService {
    private static final String OPERATION = "CREATE_ORDER";
    private final JdbcTemplate jdbc;
    private final CustomerIdentityLookup identities;
    private final CustomerOrderDirectory customers;
    private final ProductOrderDirectory products;
    private final OrderInventoryReservation inventory;
    private final AuditRecorder audit;
    private final ObjectMapper mapper;

    public OrderPlacementService(JdbcTemplate jdbc, CustomerIdentityLookup identities,
            CustomerOrderDirectory customers, ProductOrderDirectory products,
            OrderInventoryReservation inventory, AuditRecorder audit, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.identities = identities;
        this.customers = customers;
        this.products = products;
        this.inventory = inventory;
        this.audit = audit;
        this.mapper = mapper;
    }

    @Transactional
    public String place(String issuer, String subject, String rawKey, PlaceOrderCommand request) {
        UUID customerId = identities.findCustomerId(issuer, subject)
                .orElseThrow(OrderAccessDeniedException::new);
        String key = normalizeKey(rawKey);
        NormalizedRequest normalized = normalize(request);
        byte[] hash = hash(canonicalJson(customerId, normalized));
        UUID orderId = UUID.randomUUID();
        Instant now = Instant.now();

        int claimed = jdbc.update("""
                INSERT INTO orders.idempotency_record
                    (id, customer_id, operation, idempotency_key, canonicalization_version,
                     request_hash, order_id, response_status, response_body, created_at)
                VALUES (?, ?, ?, ?, 1, ?, ?, NULL, NULL, ?)
                ON CONFLICT (customer_id, operation, idempotency_key) DO NOTHING
                """, UUID.randomUUID(), customerId, OPERATION, key, hash, orderId, Timestamp.from(now));
        if (claimed == 0) {
            ExistingIdempotency existing = jdbc.queryForObject("""
                    SELECT request_hash, response_status, response_body
                    FROM orders.idempotency_record
                    WHERE customer_id = ? AND operation = ? AND idempotency_key = ?
                    """, (rs, row) -> new ExistingIdempotency(rs.getBytes("request_hash"),
                    (Integer) rs.getObject("response_status"), rs.getString("response_body")),
                    customerId, OPERATION, key);
            if (!MessageDigest.isEqual(hash, existing.hash())) throw new OrderIdempotencyConflictException();
            if (existing.status() == null || existing.body() == null) {
                throw new IllegalStateException("Committed idempotency record has no response representation");
            }
            return existing.body();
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

        jdbc.update("""
                INSERT INTO orders.order_header
                    (id, customer_id, customer_commercial_name, customer_tax_identifier, status,
                     fulfillment_method, delivery_postal_code, delivery_street, delivery_number,
                     delivery_district, delivery_city, delivery_state, delivery_country,
                     delivery_complement, delivery_recipient, currency, total, created_at)
                VALUES (?, ?, ?, ?, 'CONFIRMED', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'BRL', ?, ?)
                """, orderId, customer.id(), customer.commercialName(), customer.taxIdentifier(),
                normalized.fulfillmentMethod().name(), normalized.address().postalCode(),
                normalized.address().street(), normalized.address().number(), normalized.address().district(),
                normalized.address().city(), normalized.address().state(), normalized.address().country(),
                normalized.address().complement(), normalized.address().recipient(), total, Timestamp.from(now));

        int lineNumber = 1;
        for (OrderLineSnapshot line : snapshots) {
            jdbc.update("""
                    INSERT INTO orders.order_line
                        (order_id, line_number, product_id, sku_snapshot, description_snapshot,
                         quantity, unit_price, line_total, currency)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, orderId, lineNumber++, line.productId(), line.sku(), line.description(),
                    line.quantity(), line.unitPrice(), line.lineTotal(), line.currency());
        }

        inventory.reserveForOrder(orderId, reservationLines);
        audit.record(new AuditEvent(issuer, subject, "ORDER_CREATED", "ORDER", orderId, now,
                "customerId=" + customer.id() + ";lineCount=" + snapshots.size()
                        + ";total=" + total.toPlainString() + ";currency=BRL"));

        OrderCreatedView response = new OrderCreatedView(orderId, customer.id(), customer.commercialName(),
                OrderStatus.CONFIRMED, normalized.fulfillmentMethod(), addressResponse(normalized.address()), total.toPlainString(), "BRL", now,
                snapshots.stream().map(line -> new OrderLineView(line.productId(), line.sku(),
                        line.description(), line.quantity(), line.unitPrice().toPlainString(),
                        line.lineTotal().toPlainString(), line.currency())).toList());
        String body;
        try { body = mapper.writeValueAsString(response); }
        catch (JsonProcessingException exception) { throw new IllegalStateException("Could not serialize order response", exception); }
        jdbc.update("""
                UPDATE orders.idempotency_record
                SET response_status = 201, response_body = ?
                WHERE customer_id = ? AND operation = ? AND idempotency_key = ?
                """, body, customerId, OPERATION, key);
        return body;
    }

    @Transactional(readOnly = true)
    public OrderPageView list(String issuer, String subject, boolean customerRole,
                                  int page, int size, String sort, String direction) {
        validatePage(page, size);
        String sortColumn = switch (sort == null ? "createdAt" : sort) {
            case "createdAt" -> "created_at";
            case "total" -> "total";
            case "status" -> "status";
            default -> throw new OrderPlacementException("Unsupported order sort field");
        };
        if (direction == null || !(direction.equalsIgnoreCase("asc") || direction.equalsIgnoreCase("desc"))) throw new OrderPlacementException("Unsupported order sort direction");
        String sortDirection = "asc".equalsIgnoreCase(direction) ? "ASC" : "DESC";
        UUID customerId = customerRole ? resolveCustomer(issuer, subject) : null;
        String where = customerId == null ? "" : " WHERE customer_id = ?";
        Long count = customerId == null
                ? jdbc.queryForObject("SELECT COUNT(*) FROM orders.order_header", Long.class)
                : jdbc.queryForObject("SELECT COUNT(*) FROM orders.order_header WHERE customer_id = ?", Long.class, customerId);
        List<OrderSummaryView> rows = customerId == null
                ? jdbc.query("SELECT id,status,fulfillment_method,total,currency,created_at FROM orders.order_header ORDER BY "
                    + sortColumn + " " + sortDirection + " LIMIT ? OFFSET ?", (rs, n) ->
                    new OrderSummaryView(rs.getObject("id", UUID.class), OrderStatus.valueOf(rs.getString("status")),
                    FulfillmentMethod.valueOf(rs.getString("fulfillment_method")), rs.getBigDecimal("total").toPlainString(),
                    rs.getString("currency"), rs.getTimestamp("created_at").toInstant()), size, (long) page * size)
                : jdbc.query("SELECT id,status,fulfillment_method,total,currency,created_at FROM orders.order_header"
                    + where + " ORDER BY " + sortColumn + " " + sortDirection + " LIMIT ? OFFSET ?", (rs, n) ->
                    new OrderSummaryResponse(rs.getObject("id", UUID.class), OrderStatus.valueOf(rs.getString("status")),
                    FulfillmentMethod.valueOf(rs.getString("fulfillment_method")), rs.getBigDecimal("total").toPlainString(),
                    rs.getString("currency"), rs.getTimestamp("created_at").toInstant()), customerId, size, (long) page * size);
        int pages = (int) Math.ceil(count / (double) size);
        return new OrderPageView(rows, page, size, count, pages);
    }

    @Transactional(readOnly = true)
    public OrderDetailView get(String issuer, String subject, boolean customerRole, UUID orderId) {
        UUID customerId = customerRole ? resolveCustomer(issuer, subject) : null;
        List<OrderHeader> found = jdbc.query("""
                SELECT id, customer_id, customer_commercial_name, status, fulfillment_method,
                       delivery_postal_code, delivery_street, delivery_number, delivery_district,
                       delivery_city, delivery_state, delivery_country, delivery_complement, delivery_recipient,
                       total, currency, created_at
                FROM orders.order_header WHERE id = ?
                """, (rs, n) -> new OrderHeader(rs.getObject("id", UUID.class),
                rs.getObject("customer_id", UUID.class), rs.getString("customer_commercial_name"),
                OrderStatus.valueOf(rs.getString("status")), FulfillmentMethod.valueOf(rs.getString("fulfillment_method")),
                new OrderAddressView(rs.getString("delivery_postal_code"), rs.getString("delivery_street"), rs.getString("delivery_number"), rs.getString("delivery_district"), rs.getString("delivery_city"), rs.getString("delivery_state"), rs.getString("delivery_country"), rs.getString("delivery_complement"), rs.getString("delivery_recipient")),
                rs.getBigDecimal("total").toPlainString(), rs.getString("currency"),
                rs.getTimestamp("created_at").toInstant()), orderId);
        if (found.isEmpty() || (customerId != null && !customerId.equals(found.getFirst().customerId()))) {
            throw new OrderNotFoundException();
        }
        OrderHeader header = found.getFirst();
        List<OrderLineView> lines = jdbc.query("""
                SELECT product_id, sku_snapshot, description_snapshot, quantity, unit_price, line_total, currency
                FROM orders.order_line WHERE order_id = ? ORDER BY line_number
                """, (rs, n) -> new OrderLineResponse(rs.getObject("product_id", UUID.class),
                rs.getString("sku_snapshot"), rs.getString("description_snapshot"), rs.getLong("quantity"),
                rs.getBigDecimal("unit_price").toPlainString(), rs.getBigDecimal("line_total").toPlainString(),
                rs.getString("currency")), orderId);
        return new OrderDetailView(header.id(), header.customerId(), header.customerName(), header.status(),
                header.fulfillment(), header.address(), header.total(), header.currency(), header.createdAt(), lines);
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
        try { return mapper.writeValueAsString(root); }
        catch (JsonProcessingException exception) { throw new IllegalStateException("Could not canonicalize request", exception); }
    }

    private byte[] hash(String canonical) {
        try { return MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
        catch (NoSuchAlgorithmException exception) { throw new IllegalStateException("SHA-256 is unavailable", exception); }
    }

    private String normalizeKey(String raw) {
        if (raw == null) throw new OrderPlacementException("Idempotency-Key is required");
        String key = raw.trim();
        if (!key.matches("[\\x21-\\x7E]{1,128}")) throw new OrderPlacementException("Idempotency-Key must contain 1–128 printable ASCII characters");
        return key;
    }

    private OrderAddressView addressResponse(NormalizedAddress address) {
        if (address.postalCode() == null) return null;
        return new OrderAddressView(address.postalCode(), address.street(), address.number(), address.district(), address.city(), address.state(), address.country(), address.complement(), address.recipient());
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
        static NormalizedAddress empty() { return new NormalizedAddress(null,null,null,null,null,null,null,null,null); }
    }
    private record NormalizedRequest(FulfillmentMethod fulfillmentMethod, List<NormalizedLine> lines, NormalizedAddress address) {}
    private record ExistingIdempotency(byte[] hash, Integer status, String body) {}
    private record OrderHeader(UUID id, UUID customerId, String customerName, OrderStatus status,
                               FulfillmentMethod fulfillment, OrderAddressView address, String total, String currency, Instant createdAt) {}
}
