package com.easadv.enterpriseorderplatform.audit.infrastructure;
import com.easadv.enterpriseorderplatform.audit.application.*;
import org.springframework.stereotype.Component;
@Component
public class JpaAuditRecorder implements AuditRecorder {
 private final AuditRecordJpaRepository repository;
 public JpaAuditRecorder(AuditRecordJpaRepository repository) { this.repository=repository; }
 @Override public void record(AuditEvent event) { repository.save(AuditRecordJpaEntity.from(event)); }
}
