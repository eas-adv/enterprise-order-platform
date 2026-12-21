package com.easadv.enterpriseorderplatform.customers.api;

import com.easadv.enterpriseorderplatform.customers.application.CustomerApplicationService;
import com.easadv.enterpriseorderplatform.customers.application.CustomerActor;
import com.easadv.enterpriseorderplatform.customers.application.CustomerOnboardingSubmission;
import com.easadv.enterpriseorderplatform.customers.domain.Customer;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.UUID;

@Tag(name = "Customers", description = "Customer self-service onboarding and profile operations.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/customers")
public class CustomerController {
    private final CustomerApplicationService customers;

    public CustomerController(CustomerApplicationService customers) {
        this.customers = customers;
    }

    @Operation(
            summary = "Get own onboarding state",
            description = "CUSTOMER only. Returns NOT_STARTED when the authenticated issuer/subject has no customer link.")
    @GetMapping("/me/onboarding")
    @PreAuthorize("hasRole('CUSTOMER')")
    public CustomerOnboardingResponse getOnboardingState(@AuthenticationPrincipal Jwt jwt) {
        return CustomerOnboardingResponse.from(
                customers.getOnboardingState(jwt.getIssuer().toString(), jwt.getSubject()));
    }

    @Operation(
            summary = "Submit own customer onboarding profile",
            description = "CUSTOMER only. Creates a pending customer and links it to the authenticated issuer/subject.")
    @PostMapping("/me/onboarding")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<CustomerOnboardingResponse> submitOnboarding(
            @Valid @RequestBody CustomerProfileRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        CustomerOnboardingSubmission result = customers.submitOnboarding(
                jwt.getIssuer().toString(), jwt.getSubject(), request.toCommand());
        Customer customer = result.customer();
        CustomerOnboardingResponse response = CustomerOnboardingResponse.from(customer);
        if (result.created()) {
            return ResponseEntity.created(URI.create("/api/customers/me/onboarding")).body(response);
        }
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Get own customer profile",
            description = "CUSTOMER only. The customer is resolved from the authenticated JWT issuer and subject.")
    @GetMapping("/me")
    @PreAuthorize("hasRole('CUSTOMER')")
    public CustomerResponse getOwnProfile(@AuthenticationPrincipal Jwt jwt) {
        return CustomerResponse.from(customers.getOwnProfile(jwt.getIssuer().toString(), jwt.getSubject()));
    }

    @Operation(summary = "Update own customer profile",
            description = "Updates the profile resolved from the authenticated JWT issuer and subject.")
    @PutMapping("/me")
    @PreAuthorize("hasRole('CUSTOMER')")
    public CustomerResponse updateOwnProfile(
            @Valid @RequestBody CustomerProfileRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return CustomerResponse.from(customers.updateOwnProfile(
                jwt.getIssuer().toString(), jwt.getSubject(), request.toCommand()));
    }

    private CustomerActor actor(Jwt jwt) {
        return new CustomerActor(jwt.getIssuer().toString(), jwt.getSubject());
    }
}
