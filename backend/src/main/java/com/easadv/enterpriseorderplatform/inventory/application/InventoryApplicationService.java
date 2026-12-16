package com.easadv.enterpriseorderplatform.inventory.application;

import com.easadv.enterpriseorderplatform.audit.application.AuditEvent;
import com.easadv.enterpriseorderplatform.audit.application.AuditRecorder;
import com.easadv.enterpriseorderplatform.inventory.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
@Transactional
public class InventoryApplicationService implements InventoryAvailability, InventoryReservation,
        InventoryReservationConsumption, InventoryReservationRelease {
    private final InventoryStore store;
    private final AuditRecorder audit;
    private final InventoryActorProvider actors;

    public InventoryApplicationService(InventoryStore store, AuditRecorder audit, InventoryActorProvider actors) {
        this.store = store;
        this.audit = audit;
        this.actors = actors;
    }

    @Override
    @Transactional(readOnly = true)
    public StockBalanceSnapshot getAvailability(UUID productId) {
        StockBalance balance = store.findBalance(productId);
        return new StockBalanceSnapshot(productId, balance.onHand(), balance.reserved(), balance.available());
    }

    public StockBalanceSnapshot openBalance(UUID productId, long quantity, String note) {
        if (quantity <= 0) throw new IllegalArgumentException("Opening quantity must be positive");
        validateNote(note);
        InventoryActor actor = actors.currentActor();
        Instant now = Instant.now();
        StockBalance current = store.lockOrCreateBalance(productId);
        if (store.hasOpeningBalance(productId) || current.onHand() != 0 || current.reserved() != 0) {
            throw new IllegalStateException("Opening balance has already been registered");
        }
        StockBalance updated = current.open(quantity);
        store.insertAdjustment(UUID.randomUUID(), productId, 0, quantity, quantity,
                StockAdjustmentReason.OPENING_BALANCE, note, actor, now);
        store.saveBalance(productId, updated, now);
        audit.record(new AuditEvent(actor.issuer(), actor.subject(), "STOCK_OPENING_BALANCE_CREATED",
                "PRODUCT", productId, now, "quantity=" + quantity));
        return snapshot(productId, updated);
    }

    public StockBalanceSnapshot adjust(StockAdjustmentCommand command) {
        InventoryActor actor = actors.currentActor();
        Instant now = Instant.now();
        StockBalance current = store.lockOrCreateBalance(command.productId());
        requireOpeningBalance(command.productId());
        StockBalance updated = current.adjust(command.delta());
        store.insertAdjustment(UUID.randomUUID(), command.productId(), current.onHand(), command.delta(),
                updated.onHand(), command.reason(), command.note(), actor, now);
        store.saveBalance(command.productId(), updated, now);
        audit.record(new AuditEvent(actor.issuer(), actor.subject(), "STOCK_ADJUSTED",
                "PRODUCT", command.productId(), now, "reason=" + command.reason() + ";delta=" + command.delta()));
        return snapshot(command.productId(), updated);
    }

    @Override
    public UUID reserveForOrder(UUID orderId, List<StockReservationLine> requestedLines) {
        if (orderId == null) throw new IllegalArgumentException("Order ID is required");
        if (requestedLines == null || requestedLines.isEmpty()) throw new IllegalArgumentException("Reservation requires at least one line");
        Map<UUID, Long> lines = new TreeMap<>();
        for (StockReservationLine line : requestedLines) {
            if (lines.putIfAbsent(line.productId(), line.quantity()) != null) {
                throw new IllegalArgumentException("Duplicate product in reservation");
            }
        }
        store.lockOrder(orderId);
        InventoryActor actor = actors.currentActor();
        Instant now = Instant.now();
        UUID reservationId = UUID.randomUUID();
        List<UUID> productIds = List.copyOf(lines.keySet());
        store.ensureBalanceRows(productIds);
        Map<UUID, StockBalance> balances = store.lockBalances(productIds);
        for (UUID productId : productIds) {
            requireOpeningBalance(productId);
            StockBalance balance = balances.get(productId);
            if (balance == null || lines.get(productId) > balance.available()) {
                throw new InsufficientAvailableStockException();
            }
        }
        for (UUID productId : productIds) {
            StockBalance updated = balances.get(productId).reserve(lines.get(productId));
            store.saveBalance(productId, updated, now);
        }
        store.insertReservation(reservationId, orderId, lines, now);
        audit.record(new AuditEvent(actor.issuer(), actor.subject(), "STOCK_RESERVED",
                "STOCK_RESERVATION", reservationId, now, "orderId=" + orderId + ";lineCount=" + lines.size()));
        return reservationId;
    }

    @Override
    public void consumeOrderReservations(UUID orderId) {
        transitionReservation(orderId, true);
    }

    @Override
    public void releaseOrderReservations(UUID orderId) {
        transitionReservation(orderId, false);
    }

    private void transitionReservation(UUID orderId, boolean consume) {
        if (orderId == null) throw new IllegalArgumentException("Order ID is required");
        store.lockOrder(orderId);
        InventoryActor actor = actors.currentActor();
        Instant now = Instant.now();
        InventoryStore.ReservationBatch batch = store.findReservation(orderId)
                .orElseThrow(ReservationTransitionConflictException::new);
        List<UUID> productIds = batch.lines().keySet().stream().sorted().toList();
        Map<UUID, StockBalance> balances = store.lockBalances(productIds);
        ReservationStatus next;
        try {
            next = consume ? batch.status().consume() : batch.status().release();
        } catch (IllegalStateException exception) {
            throw new ReservationTransitionConflictException();
        }
        for (UUID productId : productIds) {
            StockBalance current = balances.get(productId);
            long quantity = batch.lines().get(productId);
            StockBalance updated;
            try {
                updated = consume ? current.consume(quantity) : current.release(quantity);
            } catch (IllegalStateException exception) {
                throw new ReservationTransitionConflictException();
            }
            store.saveBalance(productId, updated, now);
        }
        try {
            store.updateReservationStatus(batch.id(), batch.status(), next, now);
        } catch (IllegalStateException exception) {
            throw new ReservationTransitionConflictException();
        }
        audit.record(new AuditEvent(actor.issuer(), actor.subject(),
                consume ? "STOCK_RESERVATION_CONSUMED" : "STOCK_RESERVATION_RELEASED",
                "STOCK_RESERVATION", batch.id(), now, "orderId=" + orderId));
    }

    private void requireOpeningBalance(UUID productId) {
        if (!store.hasOpeningBalance(productId)) {
            throw new IllegalStateException("Opening balance is required before stock movement");
        }
    }

    private StockBalanceSnapshot snapshot(UUID productId, StockBalance balance) {
        return new StockBalanceSnapshot(productId, balance.onHand(), balance.reserved(), balance.available());
    }

    private void validateNote(String note) {
        if (note != null && note.length() > 500) throw new IllegalArgumentException("Note cannot exceed 500 characters");
    }
}
