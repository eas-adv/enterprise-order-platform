package com.easadv.enterpriseorderplatform.customers.api;
import com.easadv.enterpriseorderplatform.customers.application.*;
import com.easadv.enterpriseorderplatform.customers.domain.Customer;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;
@RestController @RequestMapping("/api/customers")
public class CustomerController {
 private final CustomerApplicationService customers;
 public CustomerController(CustomerApplicationService customers) { this.customers=customers; }
 @PostMapping @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasRole('ADMINISTRATOR')")
 public CustomerResponse provision(@Valid @RequestBody ProvisionCustomerRequest request,@AuthenticationPrincipal Jwt jwt) {
  Customer customer=customers.provision(request.profile().toCommand(),request.identitySubject(),actor(jwt));
  return CustomerResponse.from(customer);
 }
 @GetMapping("/me") @PreAuthorize("hasRole('CUSTOMER')")
 public CustomerResponse getOwnProfile(@AuthenticationPrincipal Jwt jwt) {
  return CustomerResponse.from(customers.getOwnProfile(jwt.getIssuer().toString(),jwt.getSubject()));
 }
 @PutMapping("/me") @PreAuthorize("hasRole('CUSTOMER')")
 public CustomerResponse updateOwnProfile(@Valid @RequestBody CustomerProfileRequest request,@AuthenticationPrincipal Jwt jwt) {
  return CustomerResponse.from(customers.updateOwnProfile(jwt.getIssuer().toString(),jwt.getSubject(),request.toCommand()));
 }
 @PatchMapping("/{customerId}/status") @PreAuthorize("hasRole('ADMINISTRATOR')")
 public CustomerResponse changeStatus(@PathVariable UUID customerId,@Valid @RequestBody ChangeCustomerStatusRequest request,
  @AuthenticationPrincipal Jwt jwt) {
  return CustomerResponse.from(customers.changeStatus(customerId,request.status(),actor(jwt)));
 }
 private CustomerActor actor(Jwt jwt) { return new CustomerActor(jwt.getIssuer().toString(),jwt.getSubject()); }
}
