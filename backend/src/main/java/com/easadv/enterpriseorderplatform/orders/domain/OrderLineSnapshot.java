package com.easadv.enterpriseorderplatform.orders.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

public record OrderLineSnapshot(UUID productId, String sku, String description,
                                long quantity, BigDecimal unitPrice, String currency,
                                BigDecimal lineTotal) {
    public static OrderLineSnapshot create(UUID productId, String sku, String description,
                                           long quantity, BigDecimal unitPrice, String currency) {
        if (productId == null || sku == null || sku.isBlank() || sku.length() > 64
                || description == null || description.isBlank() || description.length() > 1000
                || quantity <= 0 || unitPrice == null || unitPrice.signum() < 0) {
            throw new IllegalArgumentException("Invalid order line");
        }
        if (!"BRL".equals(currency) || unitPrice.scale() > 2) {
            throw new IllegalArgumentException("Unsupported currency or price precision");
        }
        BigDecimal total = unitPrice.multiply(BigDecimal.valueOf(quantity))
                .setScale(2, RoundingMode.UNNECESSARY);
        if (total.precision() > 19 || total.precision() - total.scale() > 17) {
            throw new ArithmeticException("Order line total exceeds NUMERIC(19,2)");
        }
        return new OrderLineSnapshot(productId, sku, description, quantity,
                unitPrice.setScale(2, RoundingMode.UNNECESSARY), currency, total);
    }
}
