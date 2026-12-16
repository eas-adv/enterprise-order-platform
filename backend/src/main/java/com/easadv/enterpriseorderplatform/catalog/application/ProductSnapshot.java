package com.easadv.enterpriseorderplatform.catalog.application;

import java.math.BigDecimal;
import java.util.UUID;

public record ProductSnapshot(
        UUID productId,
        String sku,
        String description,
        BigDecimal unitPrice,
        String currency
) {
}
