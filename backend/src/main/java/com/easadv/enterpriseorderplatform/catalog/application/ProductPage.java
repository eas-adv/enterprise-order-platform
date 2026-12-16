package com.easadv.enterpriseorderplatform.catalog.application;

import com.easadv.enterpriseorderplatform.catalog.domain.Product;

import java.util.List;

public record ProductPage(
        List<Product> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
    public ProductPage {
        content = List.copyOf(content);
    }
}
