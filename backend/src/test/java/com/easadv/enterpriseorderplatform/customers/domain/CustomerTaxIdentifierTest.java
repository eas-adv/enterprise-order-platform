package com.easadv.enterpriseorderplatform.customers.domain;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class CustomerTaxIdentifierTest {
 @Test void normalizesCpf() { assertEquals("52998224725",CustomerTaxIdentifier.normalizeAndValidate("529.982.247-25",CustomerType.INDIVIDUAL)); }
 @Test void normalizesCnpj() { assertEquals("11222333000181",CustomerTaxIdentifier.normalizeAndValidate("11.222.333/0001-81",CustomerType.LEGAL_ENTITY)); }
 @Test void rejectsInvalidCpfCheckDigits() { assertThrows(IllegalArgumentException.class,()->CustomerTaxIdentifier.normalizeAndValidate("52998224724",CustomerType.INDIVIDUAL)); }
 @Test void rejectsRepeatedDigits() { assertThrows(IllegalArgumentException.class,()->CustomerTaxIdentifier.normalizeAndValidate("11111111111",CustomerType.INDIVIDUAL)); }
 @Test void rejectsWrongIdentifierType() { assertThrows(IllegalArgumentException.class,()->CustomerTaxIdentifier.normalizeAndValidate("52998224725",CustomerType.LEGAL_ENTITY)); }
}
