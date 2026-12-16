package com.easadv.enterpriseorderplatform.inventory.application;

import java.util.UUID;

public record StockReservationLine(UUID productId, long quantity) {
    public StockReservationLine {
        if (productId == null) throw new IllegalArgumentException("Product ID is required");
        if (quantity <= 0) throw new IllegalArgumentException("Reservation quantity must be positive");
    }
}
