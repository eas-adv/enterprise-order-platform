package com.easadv.enterpriseorderplatform.inventory.application.contract;

import java.util.UUID;

public record OrderReservationLine(UUID productId, long quantity) {
    public OrderReservationLine {
        if (productId == null) throw new IllegalArgumentException("Product ID is required");
        if (quantity <= 0) throw new IllegalArgumentException("Reservation quantity must be positive");
    }
}
