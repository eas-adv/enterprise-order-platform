package com.easadv.enterpriseorderplatform.customers.application;

import java.time.Instant;
import java.util.UUID;

/**
 * Administrative lifecycle decision, projected from the public Audit application contract.
 */
public record CustomerDecisionHistoryEntry(
        UUID id,
        String action,
        String actorIssuer,
        String actorSubject,
        Instant occurredAt,
        String from,
        String to,
        String reason) {
}
