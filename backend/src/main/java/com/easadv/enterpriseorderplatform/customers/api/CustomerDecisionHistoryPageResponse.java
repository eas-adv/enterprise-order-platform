package com.easadv.enterpriseorderplatform.customers.api;

import com.easadv.enterpriseorderplatform.customers.application.CustomerDecisionHistoryPage;

import java.time.Instant;
import java.util.List;

/**
 * Public, privacy-minimized representation of customer lifecycle decision history.
 */
public record CustomerDecisionHistoryPageResponse(
        List<DecisionItem> content,
        int page,
        int size,
        long totalElements,
        int totalPages) {

    public CustomerDecisionHistoryPageResponse {
        content = List.copyOf(content);
    }

    static CustomerDecisionHistoryPageResponse from(CustomerDecisionHistoryPage page) {
        return new CustomerDecisionHistoryPageResponse(
                page.entries().stream()
                        .map(entry -> new DecisionItem(
                                entry.action(),
                                entry.actorSubject(),
                                entry.occurredAt(),
                                entry.reason()))
                        .toList(),
                page.page(),
                page.size(),
                page.totalElements(),
                page.totalPages());
    }

    public record DecisionItem(
            String action,
            String actorSubject,
            Instant occurredAt,
            String reason) {
    }
}
