package com.easadv.enterpriseorderplatform.inventory.api;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.easadv.enterpriseorderplatform.inventory.application.InventoryApplicationService;
import com.easadv.enterpriseorderplatform.inventory.application.InventoryQueryService;
import com.easadv.enterpriseorderplatform.inventory.application.InventoryProductPage;
import com.easadv.enterpriseorderplatform.inventory.application.StockAdjustmentCommand;
import com.easadv.enterpriseorderplatform.inventory.application.StockBalanceSnapshot;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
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

    @GetMapping("/{productId}")
    public StockBalanceSnapshot get(@PathVariable UUID productId) {
        return queries.getAvailability(productId);
    }

    @GetMapping
    public InventoryProductPage list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "sku") String sortBy,
            @RequestParam(defaultValue = "ASC") String direction) {
        return queries.list(page, size, sortBy, direction);
    }

    @PostMapping("/{productId}/opening-balance")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('INVENTORY_OPERATOR','ADMINISTRATOR')")
    public StockBalanceSnapshot open(@PathVariable UUID productId,
                                     @Valid @RequestBody OpeningBalanceRequest request) {
        queries.requireProductExists(productId);
        return inventory.openBalance(productId, request.quantity(), request.note());
    }

    @PostMapping("/{productId}/adjustments")
    @PreAuthorize("hasAnyRole('INVENTORY_OPERATOR','ADMINISTRATOR')")
    public StockBalanceSnapshot adjust(@PathVariable UUID productId,
                                       @Valid @RequestBody StockAdjustmentRequest request) {
        queries.requireProductExists(productId);
        return inventory.adjust(new StockAdjustmentCommand(productId, request.delta(),
                request.reasonCode(), request.note()));
    }
}
