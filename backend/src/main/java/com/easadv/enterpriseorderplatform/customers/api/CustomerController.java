package com.easadv.enterpriseorderplatform.customers.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.easadv.enterpriseorderplatform.customers.application.*;
import com.easadv.enterpriseorderplatform.customers.domain.Customer;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;
@Tag(name = "Customers", description = "Customer self-service profile and administrator provisioning/status operations.")
@SecurityRequirement(name = "bearerAuth")
@RestController @RequestMapping("/api/customers")
public class CustomerController {
 private final CustomerApplicationService customers;
 public CustomerController(CustomerApplicationService customers) { this.customers=customers; }
 @Operation(summary = "Provision a customer", description = "Administrator only. Creates a customer profile mapped to the supplied identity subject.")
 @PostMapping @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasRole('ADMINISTRATOR')")
 public CustomerResponse provision(@Valid @RequestBody ProvisionCustomerRequest request,@AuthenticationPrincipal Jwt jwt) {
  Customer customer=customers.provision(request.profile().toCommand(),request.identitySubject(),actor(jwt));
  return CustomerResponse.from(customer);
 }
 @Operation(summary = "Get own customer profile", description = "CUSTOMER only. The customer is resolved from the authenticated JWT issuer and subject.")
 @GetMapping("/me") @PreAuthorize("hasRole('CUSTOMER')")
 public CustomerResponse getOwnProfile(@AuthenticationPrincipal Jwt jwt) {
  return CustomerResponse.from(customers.getOwnProfile(jwt.getIssuer().toString(),jwt.getSubject()));
 }
 @Operation(summary = "Update own customer profile", description = "CUSTOMER only. Updates the profile resolved from the authenticated JWT issuer and subject.")
 @PutMapping("/me") @PreAuthorize("hasRole('CUSTOMER')")
 public CustomerResponse updateOwnProfile(@Valid @RequestBody CustomerProfileRequest request,@AuthenticationPrincipal Jwt jwt) {
  return CustomerResponse.from(customers.updateOwnProfile(jwt.getIssuer().toString(),jwt.getSubject(),request.toCommand()));
 }
 @Operation(summary = "Change customer status", description = "Administrator only. Changes and audits the target customer's status.")
 @PatchMapping("/{customerId}/status") @PreAuthorize("hasRole('ADMINISTRATOR')")
 public CustomerResponse changeStatus(@PathVariable UUID customerId,@Valid @RequestBody ChangeCustomerStatusRequest request,
  @AuthenticationPrincipal Jwt jwt) {
  return CustomerResponse.from(customers.changeStatus(customerId,request.status(),actor(jwt)));
 }
 private CustomerActor actor(Jwt jwt) { return new CustomerActor(jwt.getIssuer().toString(),jwt.getSubject()); }
}
