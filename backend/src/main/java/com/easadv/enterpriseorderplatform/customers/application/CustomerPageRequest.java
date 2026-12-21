package com.easadv.enterpriseorderplatform.customers.application;

import java.util.Set;

public record CustomerPageRequest(int page, int size, String sortBy, String direction) {
    private static final Set<String> ALLOWED_SORTS =
            Set.of("createdAt", "commercialName", "status");

    public CustomerPageRequest {
        if (page < 0) {
            throw new IllegalArgumentException("Page must be zero or greater");
        }
        if (size < 1 || size > 100) {
            throw new IllegalArgumentException("Page size must be between 1 and 100");
        }
        if (sortBy == null || !ALLOWED_SORTS.contains(sortBy)) {
            throw new IllegalArgumentException("Unsupported customer sort field");
        }
        if (direction == null
                || !(direction.equalsIgnoreCase("ASC") || direction.equalsIgnoreCase("DESC"))) {
            throw new IllegalArgumentException("Sort direction must be ASC or DESC");
        }
        direction = direction.toUpperCase(java.util.Locale.ROOT);
    }
}
