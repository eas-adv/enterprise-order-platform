package com.easadv.enterpriseorderplatform.inventory.infrastructure;

import com.easadv.enterpriseorderplatform.inventory.application.*;
import com.easadv.enterpriseorderplatform.inventory.domain.*;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.sql.Timestamp;
import java.util.*;

@Repository
public class JdbcInventoryStore implements InventoryStore {
    private final JdbcTemplate jdbc;

    public JdbcInventoryStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Map<UUID, StockBalance> findBalances(List<UUID> productIds) {
        if (productIds.isEmpty()) return Map.of();
        String placeholders = String.join(",", Collections.nCopies(productIds.size(), "?"));
        String sql = "SELECT product_id,on_hand,reserved FROM inventory.stock_balance WHERE product_id IN (" + placeholders + ")";
        Map<UUID, StockBalance> balances = new HashMap<>();
        jdbc.query(sql, rs -> {
            while (rs.next()) {
                balances.put(rs.getObject("product_id", UUID.class),
                        new StockBalance(rs.getLong("on_hand"), rs.getLong("reserved")));
            }
            return null;
        }, productIds.toArray());
        return Map.copyOf(balances);
    }

    @Override
    public void lockOrder(UUID orderId) {
        jdbc.query("SELECT pg_advisory_xact_lock(hashtextextended(?::text, 0))", rs -> { while (rs.next()) { /* acquire transaction-scoped lock */ } }, orderId);
    }

    @Override
    public StockBalance findBalance(UUID productId) {
        try {
            return jdbc.queryForObject("SELECT on_hand, reserved FROM inventory.stock_balance WHERE product_id=?",
                    (rs, row) -> new StockBalance(rs.getLong("on_hand"), rs.getLong("reserved")), productId);
        } catch (EmptyResultDataAccessException exception) {
            return new StockBalance(0, 0);
        }
    }

    @Override
    public StockBalance lockOrCreateBalance(UUID productId) {
        jdbc.update("""
                INSERT INTO inventory.stock_balance(product_id,on_hand,reserved,created_at,updated_at)
                VALUES (?,0,0,now(),now()) ON CONFLICT (product_id) DO NOTHING
                """, productId);
        return lockExistingBalance(productId);
    }

    @Override
    public StockBalance lockExistingBalance(UUID productId) {
        return jdbc.queryForObject("""
                SELECT on_hand,reserved FROM inventory.stock_balance
                WHERE product_id=? FOR UPDATE
                """, (rs, row) -> new StockBalance(rs.getLong("on_hand"), rs.getLong("reserved")), productId);
    }

    @Override
    public void ensureBalanceRows(List<UUID> productIds) {
        for (UUID productId : productIds.stream().sorted().toList()) {
            jdbc.update("""
                    INSERT INTO inventory.stock_balance(product_id,on_hand,reserved,created_at,updated_at)
                    VALUES (?,0,0,now(),now()) ON CONFLICT (product_id) DO NOTHING
                    """, productId);
        }
    }

    @Override
    public Map<UUID, StockBalance> lockBalances(List<UUID> productIds) {
        Map<UUID, StockBalance> balances = new LinkedHashMap<>();
        for (UUID productId : productIds.stream().sorted().toList()) {
            balances.put(productId, lockExistingBalance(productId));
        }
        return balances;
    }

    @Override
    public boolean hasOpeningBalance(UUID productId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM inventory.stock_adjustment
                WHERE product_id=? AND reason_code='OPENING_BALANCE'
                """, Integer.class, productId);
        return count != null && count > 0;
    }

    @Override
    public void saveBalance(UUID productId, StockBalance balance, Instant now) {
        int changed = jdbc.update("""
                UPDATE inventory.stock_balance SET on_hand=?,reserved=?,updated_at=?
                WHERE product_id=?
                """, balance.onHand(), balance.reserved(), Timestamp.from(now), productId);
        if (changed != 1) throw new IllegalStateException("Stock balance update did not affect exactly one row");
    }

    @Override
    public void insertAdjustment(UUID id, UUID productId, long previous, long delta, long resulting,
                                 StockAdjustmentReason reason, String note, InventoryActor actor, Instant now) {
        jdbc.update("""
                INSERT INTO inventory.stock_adjustment
                (id,product_id,previous_quantity,delta,resulting_quantity,reason_code,note,actor_issuer,actor_subject,occurred_at)
                VALUES (?,?,?,?,?,?,?,?,?,?)
                """, id, productId, previous, delta, resulting, reason.name(), note,
                actor.issuer(), actor.subject(), Timestamp.from(now));
    }

    @Override
    public void insertReservation(UUID reservationId, UUID orderId, Map<UUID, Long> lines, Instant now) {
        jdbc.update("""
                INSERT INTO inventory.stock_reservation(id,order_id,status,created_at,updated_at)
                VALUES (?,?,'RESERVED',?,?)
                """, reservationId, orderId, Timestamp.from(now), Timestamp.from(now));
        for (var line : lines.entrySet()) {
            jdbc.update("""
                    INSERT INTO inventory.stock_reservation_line(reservation_id,product_id,quantity)
                    VALUES (?,?,?)
                    """, reservationId, line.getKey(), line.getValue());
        }
    }

    @Override
    public Optional<ReservationBatch> findReservation(UUID orderId) {
        List<ReservationHeader> headers = jdbc.query("""
                SELECT id,status FROM inventory.stock_reservation WHERE order_id=? FOR UPDATE
                """, (rs, row) -> new ReservationHeader(
                rs.getObject("id", UUID.class), ReservationStatus.valueOf(rs.getString("status"))), orderId);
        if (headers.isEmpty()) return Optional.empty();
        ReservationHeader header = headers.getFirst();
        Map<UUID, Long> lines = new LinkedHashMap<>();
        jdbc.query("""
                SELECT product_id,quantity FROM inventory.stock_reservation_line
                WHERE reservation_id=? ORDER BY product_id
                """, rs -> { lines.put(rs.getObject("product_id", UUID.class), rs.getLong("quantity")); }, header.id());
        return Optional.of(new ReservationBatch(header.id(), header.status(), lines));
    }

    @Override
    public void updateReservationStatus(UUID reservationId, ReservationStatus expected,
                                        ReservationStatus next, Instant now) {
        int changed = jdbc.update("""
                UPDATE inventory.stock_reservation SET status=?,updated_at=?
                WHERE id=? AND status=?
                """, next.name(), Timestamp.from(now), reservationId, expected.name());
        if (changed != 1) throw new IllegalStateException("Reservation state changed concurrently");
    }

    private record ReservationHeader(UUID id, ReservationStatus status) { }
}
