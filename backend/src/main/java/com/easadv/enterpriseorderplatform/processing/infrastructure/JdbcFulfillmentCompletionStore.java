package com.easadv.enterpriseorderplatform.processing.infrastructure;

import com.easadv.enterpriseorderplatform.orders.domain.FulfillmentMethod;
import com.easadv.enterpriseorderplatform.processing.application.FulfillmentCompletionStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

@Repository
public class JdbcFulfillmentCompletionStore implements FulfillmentCompletionStore {
    private final JdbcTemplate jdbc;

    public JdbcFulfillmentCompletionStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insert(UUID orderId, FulfillmentMethod fulfillmentMethod, Instant completedAt,
                       String actorIssuer, String actorSubject, String proofReference) {
        jdbc.update("""
                INSERT INTO processing.fulfillment_completion
                    (order_id, fulfillment_method, completed_at, actor_issuer, actor_subject, proof_reference)
                VALUES (?, ?, ?, ?, ?, ?)
                """, orderId, fulfillmentMethod.name(), Timestamp.from(completedAt),
                actorIssuer, actorSubject, proofReference);
    }
}
