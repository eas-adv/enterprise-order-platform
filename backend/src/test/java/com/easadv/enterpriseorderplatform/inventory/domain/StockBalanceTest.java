package com.easadv.enterpriseorderplatform.inventory.domain;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StockBalanceTest {
    @Test void availableIsDerived() {
        assertEquals(70, new StockBalance(100, 30).available());
    }
    @Test void rejectsNegativeOrOverReservedBalances() {
        assertThrows(IllegalArgumentException.class, () -> new StockBalance(-1, 0));
        assertThrows(IllegalArgumentException.class, () -> new StockBalance(10, -1));
        assertThrows(IllegalArgumentException.class, () -> new StockBalance(10, 11));
    }
    @Test void adjustmentCannotReducePhysicalBelowReserved() {
        assertThrows(InsufficientAvailableStockException.class, () -> new StockBalance(100, 30).adjust(-71));
        assertEquals(new StockBalance(30, 30), new StockBalance(100, 30).adjust(-70));
    }
    @Test void reservationConsumptionAndReleaseMaintainInvariants() {
        StockBalance reserved = new StockBalance(10, 0).reserve(7);
        assertEquals(new StockBalance(10, 7), reserved);
        assertEquals(new StockBalance(3, 0), reserved.consume(7));
        assertEquals(new StockBalance(10, 0), reserved.release(7));
    }
    @Test void arithmeticOverflowFailsRatherThanWrapping() {
        assertThrows(ArithmeticException.class, () -> new StockBalance(Long.MAX_VALUE, 0).adjust(1));
    }
}
