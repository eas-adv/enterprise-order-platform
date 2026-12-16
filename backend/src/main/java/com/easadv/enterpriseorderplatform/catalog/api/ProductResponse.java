package com.easadv.enterpriseorderplatform.catalog.api;

import com.easadv.enterpriseorderplatform.catalog.domain.Product;
import com.easadv.enterpriseorderplatform.catalog.domain.ProductStatus;

import java.time.Instant;
import java.util.UUID;

public record ProductResponse(
        UUID id,
        String sku,
        String description,
        String price,
        String currency,
        ProductStatus status,
        Instant createdAt,
        Instant updatedAt
) {
    static ProductResponse from(Product product) {
        return new ProductResponse(product.id(), product.sku(), product.description(),
                product.price().setScale(2).toPlainString(), product.currency(),
                product.status(), product.createdAt(), product.updatedAt());
    }
}
