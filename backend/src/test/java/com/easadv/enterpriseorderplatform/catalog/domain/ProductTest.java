package com.easadv.enterpriseorderplatform.catalog.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ProductTest {
    private final Instant now = Instant.parse("2026-12-16T10:00:00Z");

    @Test
    void createsActiveProductAndNormalizesSkuAndDescription() {
        Product product = Product.create(UUID.randomUUID(), " sku-001 ",
                "  Industrial Valve  ", new BigDecimal("125.90"), now);

        assertEquals("SKU-001", product.sku());
        assertEquals("Industrial Valve", product.description());
        assertEquals(new BigDecimal("125.90"), product.price());
        assertEquals("BRL", product.currency());
        assertEquals(ProductStatus.ACTIVE, product.status());
    }

    @Test
    void rejectsBlankAndOversizedSku() {
        assertThrows(IllegalArgumentException.class,
                () -> Product.create(UUID.randomUUID(), "  ", "Item", BigDecimal.ONE, now));
        assertThrows(IllegalArgumentException.class,
                () -> Product.create(UUID.randomUUID(), "X".repeat(65), "Item", BigDecimal.ONE, now));
    }

    @Test
    void rejectsBlankAndOversizedDescription() {
        assertThrows(IllegalArgumentException.class,
                () -> Product.create(UUID.randomUUID(), "SKU", "  ", BigDecimal.ONE, now));
        assertThrows(IllegalArgumentException.class,
                () -> Product.create(UUID.randomUUID(), "SKU", "X".repeat(1001), BigDecimal.ONE, now));
    }

    @Test
    void rejectsNegativePriceAndMoreThanTwoFractionalDigits() {
        assertThrows(IllegalArgumentException.class,
                () -> Product.create(UUID.randomUUID(), "SKU", "Item", new BigDecimal("-0.01"), now));
        assertThrows(IllegalArgumentException.class,
                () -> Product.create(UUID.randomUUID(), "SKU", "Item", new BigDecimal("1.234"), now));
    }

    @Test
    void rejectsPriceBeyondNumericCapacity() {
        assertThrows(IllegalArgumentException.class,
                () -> Product.create(UUID.randomUUID(), "SKU", "Item",
                        new BigDecimal("100000000000000000.00"), now));
    }

    @Test
    void onlyBrlIsSupported() {
        assertThrows(IllegalArgumentException.class,
                () -> new Product(UUID.randomUUID(), "SKU", "Item", BigDecimal.ONE,
                        "USD", ProductStatus.ACTIVE, now, now));
    }

    @Test
    void statusCanBeChangedAndRestoredWithoutChangingIdentityOrCommercialData() {
        Product product = Product.create(UUID.randomUUID(), "SKU", "Item",
                new BigDecimal("10.00"), now);
        Product inactive = product.changeStatus(ProductStatus.INACTIVE, now.plusSeconds(1));
        Product active = inactive.changeStatus(ProductStatus.ACTIVE, now.plusSeconds(2));

        assertFalse(inactive.isEligibleForNewOrders());
        assertTrue(active.isEligibleForNewOrders());
        assertEquals(product.id(), active.id());
        assertEquals(product.sku(), active.sku());
        assertEquals(product.price(), active.price());
    }
}
