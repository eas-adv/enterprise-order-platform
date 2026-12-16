package com.easadv.enterpriseorderplatform.inventory.application;

import com.easadv.enterpriseorderplatform.inventory.domain.ReservationStatus;
import com.easadv.enterpriseorderplatform.inventory.domain.StockAdjustmentReason;
import com.easadv.enterpriseorderplatform.inventory.domain.StockBalance;

import java.time.Instant;
import java.util.*;

public interface InventoryStore {
    StockBalance findBalance(UUID productId);
    Map<UUID, StockBalance> findBalances(List<UUID> productIds);
    void lockOrder(UUID orderId);
    StockBalance lockOrCreateBalance(UUID productId);
    StockBalance lockExistingBalance(UUID productId);
    void ensureBalanceRows(List<UUID> productIds);
    Map<UUID, StockBalance> lockBalances(List<UUID> productIds);
    boolean hasOpeningBalance(UUID productId);
    void saveBalance(UUID productId, StockBalance balance, Instant now);
    void insertAdjustment(UUID id, UUID productId, long previous, long delta, long resulting,
                          StockAdjustmentReason reason, String note, InventoryActor actor, Instant now);
    void insertReservation(UUID reservationId, UUID orderId, Map<UUID, Long> lines, Instant now);
    Optional<ReservationBatch> findReservation(UUID orderId);
    void updateReservationStatus(UUID reservationId, ReservationStatus expected,
                                 ReservationStatus next, Instant now);

    record ReservationBatch(UUID id, ReservationStatus status, Map<UUID, Long> lines) {
        public ReservationBatch { lines = Map.copyOf(lines); }
    }
}
