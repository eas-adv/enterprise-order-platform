package com.easadv.enterpriseorderplatform.customers.api;
import com.easadv.enterpriseorderplatform.customers.application.CustomerProfileCommand;
import com.easadv.enterpriseorderplatform.customers.domain.CustomerType;
import jakarta.validation.constraints.*;
public record CustomerProfileRequest(@NotNull CustomerType type,@Size(max=200) String fullName,
 @Size(max=200) String legalName,@Size(max=200) String tradeName,@NotBlank @Size(max=30) String taxIdentifier,
 @NotBlank @Email @Size(max=254) String email,@NotBlank @Size(max=30) String phone) {
 CustomerProfileCommand toCommand() {
  return new CustomerProfileCommand(type,fullName,legalName,tradeName,taxIdentifier,email,phone);
 }
}
