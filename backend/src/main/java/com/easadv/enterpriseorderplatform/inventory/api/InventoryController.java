package com.easadv.enterpriseorderplatform.inventory.api;

import com.easadv.enterpriseorderplatform.inventory.application.InventoryApplicationService;
import com.easadv.enterpriseorderplatform.inventory.application.StockAdjustmentCommand;
import com.easadv.enterpriseorderplatform.inventory.application.StockBalanceSnapshot;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/inventory/products")
public class InventoryController {
    private final InventoryApplicationService inventory;

    public InventoryController(InventoryApplicationService inventory) {
        this.inventory = inventory;
    }

    @GetMapping("/{productId}")
    public StockBalanceSnapshot get(@PathVariable UUID productId) {
        return inventory.getAvailability(productId);
    }

    @PostMapping("/{productId}/opening-balance")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('INVENTORY_OPERATOR','ADMINISTRATOR')")
    public StockBalanceSnapshot open(@PathVariable UUID productId,
                                     @Valid @RequestBody OpeningBalanceRequest request) {
        return inventory.openBalance(productId, request.quantity(), request.note());
    }

    @PostMapping("/{productId}/adjustments")
    @PreAuthorize("hasAnyRole('INVENTORY_OPERATOR','ADMINISTRATOR')")
    public StockBalanceSnapshot adjust(@PathVariable UUID productId,
                                       @Valid @RequestBody StockAdjustmentRequest request) {
        return inventory.adjust(new StockAdjustmentCommand(productId, request.delta(),
                request.reasonCode(), request.note()));
    }
}
