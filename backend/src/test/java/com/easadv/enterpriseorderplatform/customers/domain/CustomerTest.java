package com.easadv.enterpriseorderplatform.customers.domain;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
class CustomerTest {
 private static final Instant NOW=Instant.parse("2026-12-16T12:00:00Z");
 @Test void individualUsesFullNameAndNormalizesEmail() {
  var c=Customer.create(UUID.randomUUID(),CustomerType.INDIVIDUAL,"Ana Silva",null,null,"52998224725","ANA@example.com","11999999999",NOW);
  assertEquals("Ana Silva",c.commercialName());assertEquals("ana@example.com",c.email());assertEquals(CustomerStatus.ACTIVE,c.status());
 }
 @Test void legalEntityUsesTradeNameWhenPresent() {
  var c=Customer.create(UUID.randomUUID(),CustomerType.LEGAL_ENTITY,null,"Empresa Exemplo Ltda","Exemplo","11222333000181","financeiro@example.com","1133334444",NOW);
  assertEquals("Exemplo",c.commercialName());
 }
 @Test void legalEntityFallsBackToLegalName() {
  var c=Customer.create(UUID.randomUUID(),CustomerType.LEGAL_ENTITY,null,"Empresa Exemplo Ltda",null,"11222333000181","financeiro@example.com","1133334444",NOW);
  assertEquals("Empresa Exemplo Ltda",c.commercialName());
 }
 @Test void individualRequiresFullName() {
  assertThrows(IllegalArgumentException.class,()->Customer.create(UUID.randomUUID(),CustomerType.INDIVIDUAL,null,null,null,"52998224725","a@example.com","11999999999",NOW));
 }
 @Test void statusChangePreservesIdAndCreationTime() {
  var c=Customer.create(UUID.randomUUID(),CustomerType.INDIVIDUAL,"Ana Silva",null,null,"52998224725","a@example.com","11999999999",NOW);
  var inactive=c.changeStatus(CustomerStatus.INACTIVE,NOW.plusSeconds(30));
  assertEquals(c.id(),inactive.id());assertEquals(c.createdAt(),inactive.createdAt());assertEquals(CustomerStatus.INACTIVE,inactive.status());
 }
}
