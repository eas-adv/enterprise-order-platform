package com.easadv.enterpriseorderplatform.audit.infrastructure;
import com.easadv.enterpriseorderplatform.audit.application.AuditEvent;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
@Entity @Table(name="audit_record",schema="audit")
public class AuditRecordJpaEntity {
 @Id private UUID id;
 @Column(name="actor_issuer",nullable=false,length=512) private String actorIssuer;
 @Column(name="actor_subject",nullable=false,length=255) private String actorSubject;
 @Column(nullable=false,length=80) private String action;
 @Column(name="aggregate_type",nullable=false,length=80) private String aggregateType;
 @Column(name="aggregate_id",nullable=false) private UUID aggregateId;
 @Column(name="occurred_at",nullable=false) private Instant occurredAt;
 @Column(nullable=false,length=1000) private String details;
 protected AuditRecordJpaEntity() {}
 static AuditRecordJpaEntity from(AuditEvent e) {
  var x=new AuditRecordJpaEntity(); x.id=UUID.randomUUID(); x.actorIssuer=e.actorIssuer();
  x.actorSubject=e.actorSubject(); x.action=e.action(); x.aggregateType=e.aggregateType();
  x.aggregateId=e.aggregateId(); x.occurredAt=e.occurredAt(); x.details=e.details(); return x;
 }
}
