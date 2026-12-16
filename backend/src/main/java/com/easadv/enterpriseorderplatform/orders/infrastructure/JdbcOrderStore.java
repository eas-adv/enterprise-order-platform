package com.easadv.enterpriseorderplatform.orders.infrastructure;

import com.easadv.enterpriseorderplatform.orders.application.*;
import com.easadv.enterpriseorderplatform.orders.domain.OrderLineSnapshot;
import com.easadv.enterpriseorderplatform.orders.domain.OrderStatus;
import com.easadv.enterpriseorderplatform.orders.domain.FulfillmentMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcOrderStore implements OrderStore {
    private final JdbcTemplate jdbc;
    public JdbcOrderStore(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public boolean claimIdempotency(UUID customerId, String operation, String key,
                                    byte[] hash, UUID orderId, Instant now) {
        return jdbc.update("""
                INSERT INTO orders.idempotency_record
                    (id, customer_id, operation, idempotency_key, canonicalization_version,
                     request_hash, order_id, response_status, response_body, created_at)
                VALUES (?, ?, ?, ?, 1, ?, ?, NULL, NULL, ?)
                ON CONFLICT (customer_id, operation, idempotency_key) DO NOTHING
                """, UUID.randomUUID(), customerId, operation, key, hash, orderId, Timestamp.from(now)) == 1;
    }

    @Override
    public Optional<IdempotencyReplay> findIdempotency(UUID customerId, String operation, String key) {
        List<IdempotencyReplay> rows = jdbc.query("""
                SELECT request_hash, response_status, response_body
                FROM orders.idempotency_record
                WHERE customer_id = ? AND operation = ? AND idempotency_key = ?
                """, (rs, row) -> {
                    int status = rs.getInt("response_status");
                    Integer nullableStatus = rs.wasNull() ? null : status;
                    return new IdempotencyReplay(rs.getBytes("request_hash"), nullableStatus,
                            rs.getString("response_body"));
                }, customerId, operation, key);
        return rows.stream().findFirst();
    }

    @Override
    public void saveOrder(OrderHeaderData header, List<OrderLineSnapshot> lines) {
        var address = header.deliveryAddress();
        jdbc.update("""
                INSERT INTO orders.order_header
                    (id, customer_id, customer_commercial_name, customer_tax_identifier, status,
                     fulfillment_method, delivery_postal_code, delivery_street, delivery_number,
                     delivery_district, delivery_city, delivery_state, delivery_country,
                     delivery_complement, delivery_recipient, currency, total, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, header.id(), header.customerId(), header.customerCommercialName(),
                header.customerTaxIdentifier(), header.status().name(), header.fulfillmentMethod().name(),
                address == null ? null : address.postalCode(), address == null ? null : address.street(),
                address == null ? null : address.number(), address == null ? null : address.district(),
                address == null ? null : address.city(), address == null ? null : address.state(),
                address == null ? null : address.country(), address == null ? null : address.complement(),
                address == null ? null : address.recipient(), header.currency(), header.total(),
                Timestamp.from(header.createdAt()), Timestamp.from(header.createdAt()));
        int number = 1;
        for (OrderLineSnapshot line : lines) {
            jdbc.update("""
                    INSERT INTO orders.order_line
                        (order_id, line_number, product_id, sku_snapshot, description_snapshot,
                         quantity, unit_price, line_total, currency)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, header.id(), number++, line.productId(), line.sku(), line.description(),
                    line.quantity(), line.unitPrice(), line.lineTotal(), line.currency());
        }
    }

    @Override
    public void completeIdempotency(UUID customerId, String operation, String key, int status, String body) {
        int updated = jdbc.update("""
                UPDATE orders.idempotency_record
                SET response_status = ?, response_body = ?
                WHERE customer_id = ? AND operation = ? AND idempotency_key = ?
                """, status, body, customerId, operation, key);
        if (updated != 1) throw new IllegalStateException("Idempotency claim disappeared during order placement");
    }

    @Override
    public OrderPageData findPage(OrderQuery query) {
        String sortColumn = switch (query.sort()) {
            case "createdAt" -> "created_at";
            case "total" -> "total";
            case "status" -> "status";
            default -> throw new IllegalArgumentException("Unsupported order sort field");
        };
        String direction = switch (query.direction().toLowerCase()) {
            case "asc" -> "ASC";
            case "desc" -> "DESC";
            default -> throw new IllegalArgumentException("Unsupported order sort direction");
        };
        Long count = query.customerId() == null
                ? jdbc.queryForObject("SELECT COUNT(*) FROM orders.order_header", Long.class)
                : jdbc.queryForObject("SELECT COUNT(*) FROM orders.order_header WHERE customer_id = ?", Long.class, query.customerId());
        String sql = "SELECT id,status,fulfillment_method,total,currency,created_at FROM orders.order_header"
                + (query.customerId() == null ? "" : " WHERE customer_id = ?")
                + " ORDER BY " + sortColumn + " " + direction + " LIMIT ? OFFSET ?";
        List<OrderListItem> items = query.customerId() == null
                ? jdbc.query(sql, (rs, n) -> mapListItem(rs.getObject("id", UUID.class),
                    rs.getString("status"), rs.getString("fulfillment_method"), rs.getBigDecimal("total").toPlainString(),
                    rs.getString("currency"), rs.getTimestamp("created_at").toInstant()),
                    query.size(), (long) query.page() * query.size())
                : jdbc.query(sql, (rs, n) -> mapListItem(rs.getObject("id", UUID.class),
                    rs.getString("status"), rs.getString("fulfillment_method"), rs.getBigDecimal("total").toPlainString(),
                    rs.getString("currency"), rs.getTimestamp("created_at").toInstant()),
                    query.customerId(), query.size(), (long) query.page() * query.size());
        return new OrderPageData(items, count, (int) Math.ceil(count / (double) query.size()));
    }

    @Override
    public Optional<OrderDetailData> findDetail(UUID orderId) {
        List<OrderHeaderData> headers = jdbc.query("""
                SELECT id, customer_id, customer_commercial_name, customer_tax_identifier, status,
                       fulfillment_method, delivery_postal_code, delivery_street, delivery_number,
                       delivery_district, delivery_city, delivery_state, delivery_country,
                       delivery_complement, delivery_recipient, currency, total, created_at
                FROM orders.order_header WHERE id = ?
                """, (rs, n) -> {
                    String postalCode = rs.getString("delivery_postal_code");
                    OrderAddressView address = postalCode == null ? null : new OrderAddressView(postalCode,
                            rs.getString("delivery_street"), rs.getString("delivery_number"),
                            rs.getString("delivery_district"), rs.getString("delivery_city"),
                            rs.getString("delivery_state"), rs.getString("delivery_country"),
                            rs.getString("delivery_complement"), rs.getString("delivery_recipient"));
                    return new OrderHeaderData(rs.getObject("id", UUID.class), rs.getObject("customer_id", UUID.class),
                            rs.getString("customer_commercial_name"), rs.getString("customer_tax_identifier"),
                            OrderStatus.valueOf(rs.getString("status")),
                            FulfillmentMethod.valueOf(rs.getString("fulfillment_method")), address,
                            rs.getString("currency"), rs.getBigDecimal("total"), rs.getTimestamp("created_at").toInstant());
                }, orderId);
        if (headers.isEmpty()) return Optional.empty();
        List<OrderLineView> lines = jdbc.query("""
                SELECT product_id, sku_snapshot, description_snapshot, quantity, unit_price, line_total, currency
                FROM orders.order_line WHERE order_id = ? ORDER BY line_number
                """, (rs, n) -> new OrderLineView(rs.getObject("product_id", UUID.class),
                rs.getString("sku_snapshot"), rs.getString("description_snapshot"), rs.getLong("quantity"),
                rs.getBigDecimal("unit_price").toPlainString(), rs.getBigDecimal("line_total").toPlainString(),
                rs.getString("currency")), orderId);
        return Optional.of(new OrderDetailData(headers.getFirst(), lines));
    }

    @Override
    public boolean cancelConfirmedOrder(UUID orderId, String reason, String note,
                                        String issuer, String subject, Instant cancelledAt) {
        return jdbc.update("""
                UPDATE orders.order_header
                SET status = 'CANCELLED',
                    updated_at = ?,
                    cancelled_at = ?,
                    cancelled_by_issuer = ?,
                    cancelled_by_subject = ?,
                    cancellation_reason = ?,
                    cancellation_note = ?
                WHERE id = ? AND status = 'CONFIRMED'
                """, Timestamp.from(cancelledAt), Timestamp.from(cancelledAt), issuer, subject, reason, note, orderId) == 1;
    }

    @Override
    public boolean startConfirmedOrder(UUID orderId, String issuer, String subject, Instant startedAt) {
        return jdbc.update("""
                UPDATE orders.order_header
                SET status = 'PROCESSING',
                    processing_started_at = ?,
                    processing_started_by_issuer = ?,
                    processing_started_by_subject = ?,
                    updated_at = ?
                WHERE id = ? AND status = 'CONFIRMED'
                """, Timestamp.from(startedAt), issuer, subject, Timestamp.from(startedAt), orderId) == 1;
    }

    @Override
    public boolean completeProcessingOrder(UUID orderId, String issuer, String subject, Instant completedAt) {
        return jdbc.update("""
                UPDATE orders.order_header
                SET status = 'COMPLETED',
                    updated_at = ?
                WHERE id = ? AND status = 'PROCESSING'
                """, Timestamp.from(completedAt), orderId) == 1;
    }

    private OrderListItem mapListItem(UUID id, String status, String method, String total,
                                      String currency, Instant createdAt) {
        return new OrderListItem(id, OrderStatus.valueOf(status), FulfillmentMethod.valueOf(method),
                total, currency, createdAt);
    }
}
