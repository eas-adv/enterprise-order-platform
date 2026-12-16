package com.easadv.enterpriseorderplatform.catalog.application.contract;

import java.util.Locale;
import java.util.Set;

public record CatalogProductPageRequest(int page, int size, String sortBy, String direction) {
    private static final Set<String> ALLOWED_SORTS =
            Set.of("id", "sku", "description", "price", "status", "createdAt", "updatedAt");

    public CatalogProductPageRequest {
        if (page < 0) throw new IllegalArgumentException("Page must be zero or greater");
        if (size < 1 || size > 100) throw new IllegalArgumentException("Page size must be between 1 and 100");
        if (sortBy == null || !ALLOWED_SORTS.contains(sortBy)) {
            throw new IllegalArgumentException("Unsupported product sort field");
        }
        if (direction == null || !(direction.equalsIgnoreCase("ASC") || direction.equalsIgnoreCase("DESC"))) {
            throw new IllegalArgumentException("Sort direction must be ASC or DESC");
        }
        direction = direction.toUpperCase(Locale.ROOT);
    }
}
