package com.easadv.enterpriseorderplatform.audit.infrastructure;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;
public interface AuditRecordJpaRepository extends JpaRepository<AuditRecordJpaEntity,UUID> {}
