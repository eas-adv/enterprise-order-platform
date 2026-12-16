package com.easadv.enterpriseorderplatform.customers.api;
import com.easadv.enterpriseorderplatform.customers.domain.*;
import java.time.Instant;
import java.util.UUID;
public record CustomerResponse(UUID id,CustomerType type,String commercialName,String fullName,String legalName,
 String tradeName,String taxIdentifier,String email,String phone,CustomerStatus status,Instant createdAt,Instant updatedAt) {
 static CustomerResponse from(Customer c) {
  return new CustomerResponse(c.id(),c.type(),c.commercialName(),c.fullName(),c.legalName(),c.tradeName(),
   c.taxIdentifier(),c.email(),c.phone(),c.status(),c.createdAt(),c.updatedAt());
 }
}
