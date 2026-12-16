package com.easadv.enterpriseorderplatform.catalog.application.contract;

import java.util.UUID;

/**
 * Narrow read-only Catalog contract for Inventory product identity and paging.
 * It deliberately exposes identifiers and metadata only, never Product entities.
 */
public interface CatalogInventoryDirectory {
    boolean exists(UUID productId);

    CatalogProductIdPage listProductIds(CatalogProductPageRequest request);
}
