package com.easadv.enterpriseorderplatform.inventory.application;

import java.util.UUID;

public record StockBalanceSnapshot(UUID productId, long onHand, long reserved, long available) {
    public StockBalanceSnapshot {
        if (onHand < 0 || reserved < 0 || reserved > onHand || available != onHand - reserved) {
            throw new IllegalArgumentException("Invalid stock balance snapshot");
        }
    }
}
