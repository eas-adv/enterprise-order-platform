package com.easadv.enterpriseorderplatform.customers.api;

import com.easadv.enterpriseorderplatform.customers.application.CustomerApplicationService;
import com.easadv.enterpriseorderplatform.customers.application.CustomerPageRequest;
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
}
