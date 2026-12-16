package com.easadv.enterpriseorderplatform.inventory.application;

import com.easadv.enterpriseorderplatform.inventory.domain.StockAdjustmentReason;
import java.util.UUID;

public record StockAdjustmentCommand(UUID productId, long delta, StockAdjustmentReason reason, String note) {
    public StockAdjustmentCommand {
        if (productId == null || reason == null) throw new IllegalArgumentException("Product and reason are required");
        if (note != null && note.length() > 500) throw new IllegalArgumentException("Note cannot exceed 500 characters");
        reason.validateDelta(delta);
        if (reason == StockAdjustmentReason.OPENING_BALANCE) {
            throw new IllegalArgumentException("Use the explicit opening-balance operation");
        }
    }
}
