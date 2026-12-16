package com.easadv.enterpriseorderplatform.catalog.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

public record Product(
        UUID id,
        String sku,
        String description,
        BigDecimal price,
        String currency,
        ProductStatus status,
        Instant createdAt,
        Instant updatedAt
) {
    public static final String MVP_CURRENCY = "BRL";

    public Product {
        Objects.requireNonNull(id, "Product ID is required");
        sku = normalizeSku(sku);
        description = normalizeDescription(description);
        price = validatePrice(price);
        if (!MVP_CURRENCY.equals(currency)) {
            throw new IllegalArgumentException("Only BRL currency is supported");
        }
        Objects.requireNonNull(status, "Product status is required");
        Objects.requireNonNull(createdAt, "Creation timestamp is required");
        Objects.requireNonNull(updatedAt, "Update timestamp is required");
    }

    public static Product create(UUID id, String sku, String description, BigDecimal price, Instant now) {
        return new Product(id, sku, description, price, MVP_CURRENCY, ProductStatus.ACTIVE, now, now);
    }

    public Product update(String sku, String description, BigDecimal price, Instant now) {
        return new Product(id, sku, description, price, currency, status, createdAt, now);
    }

    public Product changeStatus(ProductStatus nextStatus, Instant now) {
        return new Product(id, sku, description, price, currency, nextStatus, createdAt, now);
    }

    public boolean isEligibleForNewOrders() {
        return status == ProductStatus.ACTIVE;
    }

    public static String normalizeSku(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("SKU is required");
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (normalized.length() > 64) {
            throw new IllegalArgumentException("SKU must contain at most 64 characters");
        }
        return normalized;
    }

    private static String normalizeDescription(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Description is required");
        }
        String normalized = value.trim();
        if (normalized.length() > 1000) {
            throw new IllegalArgumentException("Description must contain at most 1000 characters");
        }
        return normalized;
    }

    private static BigDecimal validatePrice(BigDecimal value) {
        Objects.requireNonNull(value, "Price is required");
        if (value.signum() < 0) {
            throw new IllegalArgumentException("Price cannot be negative");
        }
        if (value.scale() > 2) {
            throw new IllegalArgumentException("Price must have at most two decimal places");
        }
        if (value.precision() - value.scale() > 17) {
            throw new IllegalArgumentException("Price exceeds NUMERIC(19,2) capacity");
        }
        return value;
    }
}
