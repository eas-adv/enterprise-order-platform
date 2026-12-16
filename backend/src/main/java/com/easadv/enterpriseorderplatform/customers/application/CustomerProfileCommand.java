package com.easadv.enterpriseorderplatform.customers.application;
import com.easadv.enterpriseorderplatform.customers.domain.CustomerType;
public record CustomerProfileCommand(CustomerType type,String fullName,String legalName,String tradeName,
 String taxIdentifier,String email,String phone) {}
