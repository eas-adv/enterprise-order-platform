package com.easadv.enterpriseorderplatform.audit.infrastructure;

import com.easadv.enterpriseorderplatform.audit.application.AuditHistoryPage;
import com.easadv.enterpriseorderplatform.audit.application.AuditHistoryQuery;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.UUID;

@Component
@Transactional(readOnly = true)
public class JpaAuditHistoryQuery implements AuditHistoryQuery {

    private final AuditRecordJpaRepository repository;

    public JpaAuditHistoryQuery(AuditRecordJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public AuditHistoryPage findByAggregate(
            String aggregateType,
            UUID aggregateId,
            int page,
            int size) {
        validate(aggregateType, aggregateId, page, size);
        var result = repository.findByAggregateTypeAndAggregateIdOrderByOccurredAtAscIdAsc(
                aggregateType, aggregateId, PageRequest.of(page, size));
        return toHistoryPage(result);
    }

    @Override
    public AuditHistoryPage findByAggregateAndActions(
            String aggregateType,
            UUID aggregateId,
            Set<String> actions,
            int page,
            int size) {
        validate(aggregateType, aggregateId, page, size);
        if (actions == null || actions.isEmpty()
                || actions.stream().anyMatch(action -> action == null || action.isBlank())) {
            throw new IllegalArgumentException("At least one non-blank audit action is required");
        }
        var result = repository.findByAggregateTypeAndAggregateIdAndActionInOrderByOccurredAtAscIdAsc(
                aggregateType, aggregateId, actions, PageRequest.of(page, size));
        return toHistoryPage(result);
    }

    private void validate(String aggregateType, UUID aggregateId, int page, int size) {
        if (aggregateType == null || aggregateType.isBlank() || aggregateType.length() > 80) {
            throw new IllegalArgumentException("Aggregate type must contain between 1 and 80 characters");
        }
        if (aggregateId == null) {
            throw new IllegalArgumentException("Aggregate identifier is required");
        }
        if (page < 0) {
            throw new IllegalArgumentException("Page index must not be negative");
        }
        if (size < 1 || size > 100) {
            throw new IllegalArgumentException("Page size must be between 1 and 100");
        }
    }

    private AuditHistoryPage toHistoryPage(
            org.springframework.data.domain.Page<AuditRecordJpaEntity> result) {
        return new AuditHistoryPage(
                result.getContent().stream()
                        .map(AuditRecordJpaEntity::toHistoryEntry)
                        .toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages());
    }
}
