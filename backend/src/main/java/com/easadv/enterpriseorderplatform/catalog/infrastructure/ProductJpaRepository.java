package com.easadv.enterpriseorderplatform.catalog.infrastructure;

import com.easadv.enterpriseorderplatform.catalog.domain.ProductStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ProductJpaRepository extends JpaRepository<ProductJpaEntity, UUID> {
    Page<ProductJpaEntity> findAllByStatus(ProductStatus status, Pageable pageable);
}
