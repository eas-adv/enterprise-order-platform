package com.easadv.enterpriseorderplatform.customers.application;

import java.util.List;

public record CustomerDecisionHistoryPage(
        List<CustomerDecisionHistoryEntry> entries,
        int page,
        int size,
        long totalElements,
        int totalPages) {

    public CustomerDecisionHistoryPage {
        entries = List.copyOf(entries);
    }
}
