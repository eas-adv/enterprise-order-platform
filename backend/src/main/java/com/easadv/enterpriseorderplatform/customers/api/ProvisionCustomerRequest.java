package com.easadv.enterpriseorderplatform.customers.api;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
public record ProvisionCustomerRequest(@NotBlank @Size(max=255) String identitySubject,
 @NotNull @Valid CustomerProfileRequest profile) {}
