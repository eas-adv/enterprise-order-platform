package com.easadv.enterpriseorderplatform.customers.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CustomerTaxIdentifierTest {

    @Test
    void shouldNormalizeAndValidateCpf() {
        assertEquals("52998224725",
                CustomerTaxIdentifier.normalizeAndValidate("529.982.247-25", CustomerType.INDIVIDUAL));
    }

    @Test
    void shouldRejectInvalidCpfCheckDigits() {
        assertThrows(IllegalArgumentException.class,
                () -> CustomerTaxIdentifier.normalizeAndValidate("52998224724", CustomerType.INDIVIDUAL));
    }

    @Test
    void shouldNormalizeAndValidateLegacyNumericCnpj() {
        assertEquals("11222333000181",
                CustomerTaxIdentifier.normalizeAndValidate("11.222.333/0001-81", CustomerType.LEGAL_ENTITY));
    }

    @Test
    void shouldNormalizeAndValidateAlphanumericCnpj() {
        assertEquals("12ABC34501DE35",
                CustomerTaxIdentifier.normalizeAndValidate("12.abc.345/01de-35", CustomerType.LEGAL_ENTITY));
    }

    @Test
    void shouldValidateFirstCnpjIssuedInAlphanumericFormat() {
        assertEquals("00000000E08G12",
                CustomerTaxIdentifier.normalizeAndValidate("00.000.000/E08G-12", CustomerType.LEGAL_ENTITY));
    }

    @Test
    void shouldRejectInvalidAlphanumericCnpjCheckDigits() {
        assertThrows(IllegalArgumentException.class,
                () -> CustomerTaxIdentifier.normalizeAndValidate("12ABC34501DE36", CustomerType.LEGAL_ENTITY));
    }

    @Test
    void shouldRejectRepeatedDigits() {
        assertThrows(IllegalArgumentException.class,
                () -> CustomerTaxIdentifier.normalizeAndValidate("11111111111", CustomerType.INDIVIDUAL));
    }

    @Test
    void shouldRejectIdentifierWithWrongLengthForType() {
        assertThrows(IllegalArgumentException.class,
                () -> CustomerTaxIdentifier.normalizeAndValidate("52998224725", CustomerType.LEGAL_ENTITY));
    }
}
