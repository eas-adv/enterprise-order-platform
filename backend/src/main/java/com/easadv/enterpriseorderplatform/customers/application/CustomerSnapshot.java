package com.easadv.enterpriseorderplatform.customers.application;
import java.util.UUID;
public record CustomerSnapshot(UUID id,String customerType,String commercialName,String taxIdentifier,
 boolean eligibleForOrdering) {}
