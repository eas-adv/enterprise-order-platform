package com.easadv.enterpriseorderplatform.audit.application;

import java.util.Set;
import java.util.UUID;

/**
 * Public application query contract for retrieving an aggregate's append-only history.
 */
public interface AuditHistoryQuery {

    /**
     * Returns one page ordered chronologically by occurrence time and then audit record ID.
     *
     * @param aggregateType aggregate type to match exactly
     * @param aggregateId aggregate identifier to match exactly
     * @param page zero-based page number
     * @param size page size, from 1 through 100
     */
    AuditHistoryPage findByAggregate(
            String aggregateType,
            UUID aggregateId,
            int page,
            int size);

    /**
     * Returns one page of an aggregate's history restricted to the supplied action names.
     */
    AuditHistoryPage findByAggregateAndActions(
            String aggregateType,
            UUID aggregateId,
            Set<String> actions,
            int page,
            int size);
}
