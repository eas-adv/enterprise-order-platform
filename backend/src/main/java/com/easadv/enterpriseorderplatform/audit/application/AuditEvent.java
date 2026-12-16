package com.easadv.enterpriseorderplatform.audit.application;
import java.time.Instant;
import java.util.UUID;
public record AuditEvent(String actorIssuer,String actorSubject,String action,String aggregateType,
 UUID aggregateId,Instant occurredAt,String details) {}
