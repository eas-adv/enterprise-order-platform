package com.easadv.enterpriseorderplatform.catalog.api;

import com.easadv.enterpriseorderplatform.catalog.application.ProductPage;

import java.util.List;

public record ProductPageResponse(
        List<ProductResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
    static ProductPageResponse from(ProductPage page) {
        return new ProductPageResponse(page.content().stream().map(ProductResponse::from).toList(),
                page.page(), page.size(), page.totalElements(), page.totalPages());
    }
}
