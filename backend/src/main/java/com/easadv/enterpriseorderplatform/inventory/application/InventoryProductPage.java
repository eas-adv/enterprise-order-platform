package com.easadv.enterpriseorderplatform.inventory.application;

import java.util.List;

public record InventoryProductPage(
        List<StockBalanceSnapshot> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
    public InventoryProductPage {
        content = List.copyOf(content);
    }
}
