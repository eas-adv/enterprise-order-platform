package com.easadv.enterpriseorderplatform.audit.infrastructure;

import com.easadv.enterpriseorderplatform.audit.application.AuditEvent;
import com.easadv.enterpriseorderplatform.audit.application.AuditHistoryEntry;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "audit_record", schema = "audit")
public class AuditRecordJpaEntity {
    @Id
    private UUID id;

    @Column(name = "actor_issuer", nullable = false, length = 512)
    private String actorIssuer;

    @Column(name = "actor_subject", nullable = false, length = 255)
    private String actorSubject;

    @Column(nullable = false, length = 80)
    private String action;

    @Column(name = "aggregate_type", nullable = false, length = 80)
    private String aggregateType;

    @Column(name = "aggregate_id", nullable = false)
    private UUID aggregateId;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(nullable = false, length = 1000)
    private String details;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "metadata", nullable = false, columnDefinition = "jsonb")
    private Map<String, String> metadata;

    protected AuditRecordJpaEntity() {
    }

    static AuditRecordJpaEntity from(AuditEvent event) {
        var entity = new AuditRecordJpaEntity();
        entity.id = UUID.randomUUID();
        entity.actorIssuer = event.actorIssuer();
        entity.actorSubject = event.actorSubject();
        entity.action = event.action();
        entity.aggregateType = event.aggregateType();
        entity.aggregateId = event.aggregateId();
        entity.occurredAt = event.occurredAt();
        entity.details = event.details();
        entity.metadata = event.metadata();
        return entity;
    }

    AuditHistoryEntry toHistoryEntry() {
        return new AuditHistoryEntry(
                id, action, actorIssuer, actorSubject, occurredAt, details, metadata);
    }
}
