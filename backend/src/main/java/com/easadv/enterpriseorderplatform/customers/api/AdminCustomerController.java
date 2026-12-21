package com.easadv.enterpriseorderplatform.customers.api;

import com.easadv.enterpriseorderplatform.customers.application.CustomerApplicationService;
import com.easadv.enterpriseorderplatform.customers.application.CustomerPageRequest;
import com.easadv.enterpriseorderplatform.customers.application.CustomerActor;
import com.easadv.enterpriseorderplatform.customers.application.CustomerDecision;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import com.easadv.enterpriseorderplatform.customers.domain.CustomerStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Locale;
import java.util.UUID;

@Tag(name = "Customer Administration", description = "Administrator customer review queue and detail.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/admin/customers")
@PreAuthorize("hasRole('ADMINISTRATOR')")
public class AdminCustomerController {

    private final CustomerApplicationService customers;

    public AdminCustomerController(CustomerApplicationService customers) {
        this.customers = customers;
    }

    @Operation(
            summary = "List customers for administrative review",
            description = "Administrator only. Defaults to PENDING_APPROVAL. Offset pagination is zero-based, size is 1–100, and the queue omits CPF/CNPJ.")
    @GetMapping
    public CustomerQueuePageResponse list(
            @Parameter(description = "PENDING_APPROVAL, ACTIVE, REJECTED, SUSPENDED, or ALL.",
                    schema = @Schema(allowableValues = {"PENDING_APPROVAL", "ACTIVE", "REJECTED", "SUSPENDED", "ALL"}))
            @RequestParam(defaultValue = "PENDING_APPROVAL") String status,
            @Parameter(schema = @Schema(minimum = "0"))
            @RequestParam(defaultValue = "0") int page,
            @Parameter(schema = @Schema(minimum = "1", maximum = "100"))
            @RequestParam(defaultValue = "20") int size,
            @Parameter(schema = @Schema(allowableValues = {"createdAt", "commercialName", "status"}))
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @Parameter(schema = @Schema(allowableValues = {"ASC", "DESC"}))
            @RequestParam(defaultValue = "ASC") String direction
    ) {
        CustomerStatus filter;
        if ("ALL".equalsIgnoreCase(status)) {
            filter = null;
        } else {
            try {
                filter = CustomerStatus.valueOf(status.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException exception) {
                throw new IllegalArgumentException(
                        "Customer status filter must be PENDING_APPROVAL, ACTIVE, REJECTED, SUSPENDED or ALL");
            }
        }
        CustomerPageRequest request = new CustomerPageRequest(page, size, sortBy, direction);
        return CustomerQueuePageResponse.from(customers.listForAdministration(filter, request));
    }

    @Operation(
            summary = "Get customer review detail",
            description = "Administrator only. Returns the selected customer profile, including its tax identifier.")
    @GetMapping("/{customerId}")
    public CustomerResponse get(@PathVariable UUID customerId) {
        return CustomerResponse.from(customers.getForAdministration(customerId));
    }

    @Operation(summary = "Approve a pending customer", description = "Administrator only. Requires a reason and records the authenticated administrator in the audit history.")
    @PostMapping("/{customerId}/approval")
    public CustomerResponse approve(
            @PathVariable UUID customerId,
            @Valid @RequestBody CustomerDecisionRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return decide(customerId, CustomerDecision.APPROVE, request, jwt);
    }

    @Operation(summary = "Reject a pending customer", description = "Administrator only. Rejection is terminal in the MVP.")
    @PostMapping("/{customerId}/rejection")
    public CustomerResponse reject(
            @PathVariable UUID customerId,
            @Valid @RequestBody CustomerDecisionRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return decide(customerId, CustomerDecision.REJECT, request, jwt);
    }

    @Operation(summary = "Suspend an active customer", description = "Administrator only. Requires a reason and records the authenticated administrator in the audit history.")
    @PostMapping("/{customerId}/suspension")
    public CustomerResponse suspend(
            @PathVariable UUID customerId,
            @Valid @RequestBody CustomerDecisionRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return decide(customerId, CustomerDecision.SUSPEND, request, jwt);
    }

    @Operation(summary = "Reactivate a suspended customer", description = "Administrator only. Requires a reason and records the authenticated administrator in the audit history.")
    @PostMapping("/{customerId}/reactivation")
    public CustomerResponse reactivate(
            @PathVariable UUID customerId,
            @Valid @RequestBody CustomerDecisionRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return decide(customerId, CustomerDecision.REACTIVATE, request, jwt);
    }

    @Operation(summary = "List customer lifecycle decision history", description = "Administrator only. Returns only approval, rejection, suspension and reactivation events in chronological order.")
    @GetMapping("/{customerId}/decisions")
    public CustomerDecisionHistoryPageResponse decisions(
            @PathVariable UUID customerId,
            @Parameter(schema = @Schema(minimum = "0"))
            @RequestParam(defaultValue = "0") int page,
            @Parameter(schema = @Schema(minimum = "1", maximum = "100"))
            @RequestParam(defaultValue = "20") int size) {
        return CustomerDecisionHistoryPageResponse.from(customers.getDecisionHistory(customerId, page, size));
    }

    private CustomerResponse decide(
            UUID customerId,
            CustomerDecision decision,
            CustomerDecisionRequest request,
            Jwt jwt) {
        CustomerActor actor = new CustomerActor(jwt.getIssuer().toString(), jwt.getSubject());
        return CustomerResponse.from(customers.applyDecision(customerId, decision, request.reason(), actor));
    }

}
