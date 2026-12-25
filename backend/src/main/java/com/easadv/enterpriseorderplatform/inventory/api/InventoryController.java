package com.easadv.enterpriseorderplatform.inventory.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.easadv.enterpriseorderplatform.inventory.application.InventoryApplicationService;
import com.easadv.enterpriseorderplatform.inventory.application.InventoryQueryService;
import com.easadv.enterpriseorderplatform.inventory.application.InventoryProductPage;
import com.easadv.enterpriseorderplatform.inventory.application.StockAdjustmentCommand;
import com.easadv.enterpriseorderplatform.inventory.application.StockBalanceSnapshot;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@Tag(name = "Inventory", description = "Stock balance queries, opening balances and authorized stock adjustments.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/inventory/products")
public class InventoryController {
    private final InventoryApplicationService inventory;
    private final InventoryQueryService queries;

    public InventoryController(InventoryApplicationService inventory, InventoryQueryService queries) {
        this.inventory = inventory;
        this.queries = queries;
    }

    @Operation(summary = "Get stock balance", description = "Any authenticated role. Returns the current stock snapshot; a missing balance is represented as zero.")
    @GetMapping("/{productId}")
    public StockBalanceSnapshot get(@PathVariable UUID productId) {
        return queries.getAvailability(productId);
    }

    @Operation(summary = "List stock balances", description = "Any authenticated role may read active product stock. INACTIVE products and their metadata are included only for INVENTORY_OPERATOR and ADMINISTRATOR.")
    @GetMapping
    public InventoryProductPage list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "sku") String sortBy,
            @RequestParam(defaultValue = "ASC") String direction,
            @RequestParam(defaultValue = "false") boolean includeInactive,
            Authentication authentication) {
        boolean canViewInactive = authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_INVENTORY_OPERATOR")
                        || authority.getAuthority().equals("ROLE_ADMINISTRATOR"));
        if (includeInactive && !canViewInactive) {
            throw new AccessDeniedException("Only inventory operators and administrators may include inactive products");
        }
        return queries.list(page, size, sortBy, direction, includeInactive);
    }

    @Operation(summary = "Open stock balance", description = "INVENTORY_OPERATOR or ADMINISTRATOR. Creates the one-time positive opening balance before other stock movements.")
    @PostMapping("/{productId}/opening-balance")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('INVENTORY_OPERATOR','ADMINISTRATOR')")
    public StockBalanceSnapshot open(@PathVariable UUID productId,
                                     @Valid @RequestBody OpeningBalanceRequest request) {
        queries.requireProductExists(productId);
        return inventory.openBalance(productId, request.quantity(), request.note());
    }

    @Operation(summary = "Adjust stock", description = "INVENTORY_OPERATOR or ADMINISTRATOR. Requires an opening balance; reason code and delta sign must satisfy domain rules. OPENING_BALANCE is not accepted here.")
    @PostMapping("/{productId}/adjustments")
    @PreAuthorize("hasAnyRole('INVENTORY_OPERATOR','ADMINISTRATOR')")
    public StockBalanceSnapshot adjust(@PathVariable UUID productId,
                                       @Valid @RequestBody StockAdjustmentRequest request) {
        queries.requireProductExists(productId);
        return inventory.adjust(new StockAdjustmentCommand(productId, request.delta(),
                request.reasonCode(), request.note()));
    }
}
