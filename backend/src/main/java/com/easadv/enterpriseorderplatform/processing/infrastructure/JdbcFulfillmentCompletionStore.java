package com.easadv.enterpriseorderplatform.processing.infrastructure;

import com.easadv.enterpriseorderplatform.processing.application.FulfillmentCompletionStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import java.util.List;
import java.util.Optional;

@Repository
public class JdbcFulfillmentCompletionStore implements FulfillmentCompletionStore {
    private final JdbcTemplate jdbc;

    public JdbcFulfillmentCompletionStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insert(UUID orderId, String fulfillmentMethod, Instant completedAt,
                       String actorIssuer, String actorSubject, String proofReference) {
        jdbc.update("""
                INSERT INTO processing.fulfillment_completion
                    (order_id, fulfillment_method, completed_at, actor_issuer, actor_subject, proof_reference)
                VALUES (?, ?, ?, ?, ?, ?)
                """, orderId, fulfillmentMethod, Timestamp.from(completedAt),
                actorIssuer, actorSubject, proofReference);
    }
    @Override
    public Optional<com.easadv.enterpriseorderplatform.processing.application.FulfillmentCompletionData> find(UUID orderId) {
        List<com.easadv.enterpriseorderplatform.processing.application.FulfillmentCompletionData> rows = jdbc.query("""
                SELECT fulfillment_method, completed_at, proof_reference
                FROM processing.fulfillment_completion
                WHERE order_id = ?
                """, (rs, row) -> new com.easadv.enterpriseorderplatform.processing.application.FulfillmentCompletionData(
                rs.getString("fulfillment_method"), rs.getTimestamp("completed_at").toInstant(),
                rs.getString("proof_reference")), orderId);
        return rows.stream().findFirst();
    }

}
