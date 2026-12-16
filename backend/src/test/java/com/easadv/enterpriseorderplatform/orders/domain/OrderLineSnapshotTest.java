package com.easadv.enterpriseorderplatform.orders.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class OrderLineSnapshotTest {
    @Test
    void calculatesExactLineTotalUsingDecimalArithmetic() {
        var line = OrderLineSnapshot.create(UUID.randomUUID(), "SKU-1", "Product", 3,
                new BigDecimal("19.90"), "BRL");
        assertEquals(new BigDecimal("59.70"), line.lineTotal());
        assertEquals(new BigDecimal("19.90"), line.unitPrice());
    }

    @Test
    void rejectsZeroOrNegativeQuantity() {
        assertThrows(IllegalArgumentException.class, () -> OrderLineSnapshot.create(
                UUID.randomUUID(), "SKU-1", "Product", 0, new BigDecimal("1.00"), "BRL"));
        assertThrows(IllegalArgumentException.class, () -> OrderLineSnapshot.create(
                UUID.randomUUID(), "SKU-1", "Product", -1, new BigDecimal("1.00"), "BRL"));
    }

    @Test
    void rejectsUnsupportedCurrencyAndExcessPrecision() {
        assertThrows(IllegalArgumentException.class, () -> OrderLineSnapshot.create(
                UUID.randomUUID(), "SKU-1", "Product", 1, new BigDecimal("1.00"), "USD"));
        assertThrows(IllegalArgumentException.class, () -> OrderLineSnapshot.create(
                UUID.randomUUID(), "SKU-1", "Product", 1, new BigDecimal("1.001"), "BRL"));
    }

    @Test
    void rejectsLineTotalOutsideNumericPrecision() {
        assertThrows(ArithmeticException.class, () -> OrderLineSnapshot.create(
                UUID.randomUUID(), "SKU-1", "Product", Long.MAX_VALUE,
                new BigDecimal("99999999999999999.99"), "BRL"));
    }
}
