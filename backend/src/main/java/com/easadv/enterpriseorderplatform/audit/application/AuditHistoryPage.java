package com.easadv.enterpriseorderplatform.audit.application;

import java.util.List;

/**
 * A page of audit history items without exposing Spring Data types.
 */
public record AuditHistoryPage(
        List<AuditHistoryEntry> entries,
        int page,
        int size,
        long totalElements,
        int totalPages) {

    public AuditHistoryPage {
        entries = List.copyOf(entries);
    }
}
