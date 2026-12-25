package com.easadv.enterpriseorderplatform.inventory.application;

import java.util.UUID;

/** Inventory balance joined with non-commercial product identity from Catalog. */
public record InventoryProductSnapshot(
        UUID productId,
        String sku,
        String description,
        InventoryProductStatus status,
        long onHand,
        long reserved,
        long available
) {
    public InventoryProductSnapshot {
        if (productId == null || sku == null || description == null || status == null
                || onHand < 0 || reserved < 0 || reserved > onHand || available != onHand - reserved) {
            throw new IllegalArgumentException("Invalid inventory product snapshot");
        }
    }
}
