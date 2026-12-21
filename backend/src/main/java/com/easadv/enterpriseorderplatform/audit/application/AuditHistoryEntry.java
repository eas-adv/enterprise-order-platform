package com.easadv.enterpriseorderplatform.audit.application;

import java.time.Instant;
import java.util.UUID;

/**
 * Immutable audit history item exposed by the Audit application contract.
 */
public record AuditHistoryEntry(
        UUID id,
        String action,
        String actorIssuer,
        String actorSubject,
        Instant occurredAt,
        String details) {
}
