package com.easadv.enterpriseorderplatform.customers.api;
import com.easadv.enterpriseorderplatform.customers.domain.CustomerStatus;
import jakarta.validation.constraints.NotNull;
public record ChangeCustomerStatusRequest(@NotNull CustomerStatus status) {}
