package com.easadv.enterpriseorderplatform.catalog.application.contract;

import java.util.List;
import java.util.UUID;

public record CatalogProductIdPage(
        List<UUID> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
    public CatalogProductIdPage {
        content = List.copyOf(content);
    }
}
