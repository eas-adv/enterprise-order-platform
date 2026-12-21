package com.easadv.enterpriseorderplatform.audit.application;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record AuditEvent(
        String actorIssuer,
        String actorSubject,
        String action,
        String aggregateType,
        UUID aggregateId,
        Instant occurredAt,
        String details,
        Map<String, String> metadata) {

    public AuditEvent {
        metadata = metadata == null ? Map.of() : Map.copyOf(metadata);
    }

    public AuditEvent(
            String actorIssuer,
            String actorSubject,
            String action,
            String aggregateType,
            UUID aggregateId,
            Instant occurredAt,
            String details) {
        this(actorIssuer, actorSubject, action, aggregateType, aggregateId, occurredAt, details, Map.of());
    }
}
