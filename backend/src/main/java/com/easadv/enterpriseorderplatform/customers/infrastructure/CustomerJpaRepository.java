package com.easadv.enterpriseorderplatform.customers.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface CustomerJpaRepository extends JpaRepository<CustomerJpaEntity, UUID> {

    @Query(value = """
            SELECT *
            FROM customers.customer_profile
            WHERE (:status = 'ALL' OR status = :status)
            ORDER BY
              CASE WHEN :sortBy = 'createdAt' AND :direction = 'ASC' THEN created_at END ASC,
              CASE WHEN :sortBy = 'createdAt' AND :direction = 'DESC' THEN created_at END DESC,
              CASE WHEN :sortBy = 'commercialName' AND :direction = 'ASC'
                THEN CASE WHEN customer_type = 'INDIVIDUAL' THEN full_name
                          ELSE COALESCE(NULLIF(trade_name, ''), legal_name) END END ASC,
              CASE WHEN :sortBy = 'commercialName' AND :direction = 'DESC'
                THEN CASE WHEN customer_type = 'INDIVIDUAL' THEN full_name
                          ELSE COALESCE(NULLIF(trade_name, ''), legal_name) END END DESC,
              CASE WHEN :sortBy = 'status' AND :direction = 'ASC' THEN status END ASC,
              CASE WHEN :sortBy = 'status' AND :direction = 'DESC' THEN status END DESC,
              id ASC
            """,
            countQuery = """
            SELECT COUNT(*)
            FROM customers.customer_profile
            WHERE (:status = 'ALL' OR status = :status)
            """,
            nativeQuery = true)
    Page<CustomerJpaEntity> findReviewPage(
            @Param("status") String status,
            @Param("sortBy") String sortBy,
            @Param("direction") String direction,
            Pageable pageable);
}
