package com.easadv.enterpriseorderplatform.catalog.application.contract;

import java.util.List;

public record CatalogInventoryProductPage(
        List<CatalogInventoryProduct> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
    public CatalogInventoryProductPage {
        content = List.copyOf(content);
    }
}
