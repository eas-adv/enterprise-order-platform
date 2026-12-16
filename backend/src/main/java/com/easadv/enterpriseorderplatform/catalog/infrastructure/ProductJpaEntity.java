package com.easadv.enterpriseorderplatform.catalog.infrastructure;

import com.easadv.enterpriseorderplatform.catalog.domain.Product;
import com.easadv.enterpriseorderplatform.catalog.domain.ProductStatus;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "product", schema = "catalog")
public class ProductJpaEntity {
    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 64)
    private String sku;

    @Column(nullable = false, length = 1000)
    private String description;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal price;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ProductStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ProductJpaEntity() {
    }

    static ProductJpaEntity from(Product product) {
        ProductJpaEntity entity = new ProductJpaEntity();
        entity.id = product.id();
        entity.sku = product.sku();
        entity.description = product.description();
        entity.price = product.price();
        entity.currency = product.currency();
        entity.status = product.status();
        entity.createdAt = product.createdAt();
        entity.updatedAt = product.updatedAt();
        return entity;
    }

    Product toDomain() {
        return new Product(id, sku, description, price, currency, status, createdAt, updatedAt);
    }
}
