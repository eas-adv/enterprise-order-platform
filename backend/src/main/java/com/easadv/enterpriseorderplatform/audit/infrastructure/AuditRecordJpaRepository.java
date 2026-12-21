package com.easadv.enterpriseorderplatform.audit.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.UUID;

public interface AuditRecordJpaRepository extends JpaRepository<AuditRecordJpaEntity, UUID> {

    Page<AuditRecordJpaEntity> findByAggregateTypeAndAggregateIdOrderByOccurredAtAscIdAsc(
            String aggregateType,
            UUID aggregateId,
            Pageable pageable);

    Page<AuditRecordJpaEntity> findByAggregateTypeAndAggregateIdAndActionInOrderByOccurredAtAscIdAsc(
            String aggregateType,
            UUID aggregateId,
            Collection<String> actions,
            Pageable pageable);
}
