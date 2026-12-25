package com.easadv.enterpriseorderplatform.catalog.application.contract;

import com.easadv.enterpriseorderplatform.catalog.domain.ProductStatus;

import java.util.UUID;

/** Safe product identity exposed to Inventory without commercial pricing data. */
public record CatalogInventoryProduct(
        UUID productId,
        String sku,
        String description,
        ProductStatus status
) { }
