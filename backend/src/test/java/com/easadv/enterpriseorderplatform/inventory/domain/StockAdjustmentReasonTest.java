package com.easadv.enterpriseorderplatform.inventory.domain;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StockAdjustmentReasonTest {
    @Test void enforcesReasonSignRules() {
        assertDoesNotThrow(() -> StockAdjustmentReason.OPENING_BALANCE.validateDelta(1));
        assertDoesNotThrow(() -> StockAdjustmentReason.RECEIPT.validateDelta(1));
        assertDoesNotThrow(() -> StockAdjustmentReason.FOUND_STOCK.validateDelta(1));
        assertDoesNotThrow(() -> StockAdjustmentReason.DAMAGE.validateDelta(-1));
        assertDoesNotThrow(() -> StockAdjustmentReason.LOSS.validateDelta(-1));
        assertDoesNotThrow(() -> StockAdjustmentReason.COUNT_CORRECTION.validateDelta(1));
        assertDoesNotThrow(() -> StockAdjustmentReason.COUNT_CORRECTION.validateDelta(-1));
        assertThrows(IllegalArgumentException.class, () -> StockAdjustmentReason.DAMAGE.validateDelta(1));
        assertThrows(IllegalArgumentException.class, () -> StockAdjustmentReason.RECEIPT.validateDelta(-1));
        assertThrows(IllegalArgumentException.class, () -> StockAdjustmentReason.LOSS.validateDelta(1));
        assertThrows(IllegalArgumentException.class, () -> StockAdjustmentReason.COUNT_CORRECTION.validateDelta(0));
    }
}
