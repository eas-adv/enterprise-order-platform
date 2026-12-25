package com.easadv.enterpriseorderplatform.inventory.application;

import com.easadv.enterpriseorderplatform.catalog.application.contract.CatalogInventoryDirectory;
import com.easadv.enterpriseorderplatform.catalog.application.contract.CatalogInventoryProductPage;
import com.easadv.enterpriseorderplatform.catalog.application.contract.CatalogProductPageRequest;
import com.easadv.enterpriseorderplatform.inventory.domain.StockBalance;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Read-only Inventory queries composed through Catalog's published application contract. */
@Service
@Transactional(readOnly = true)
public class InventoryQueryService {
    private final InventoryStore inventory;
    private final CatalogInventoryDirectory catalog;

    public InventoryQueryService(InventoryStore inventory, CatalogInventoryDirectory catalog) {
        this.inventory = inventory;
        this.catalog = catalog;
    }

    public void requireProductExists(UUID productId) {
        if (!catalog.exists(productId)) throw new UnknownInventoryProductException();
    }

    public StockBalanceSnapshot getAvailability(UUID productId) {
        requireProductExists(productId);
        var balance = inventory.findBalance(productId);
        return new StockBalanceSnapshot(productId, balance.onHand(), balance.reserved(), balance.available());
    }

    public InventoryProductPage list(int page, int size, String sortBy, String direction,
                                      boolean includeInactive) {
        CatalogProductPageRequest request = new CatalogProductPageRequest(page, size, sortBy, direction);
        CatalogInventoryProductPage products = catalog.listProducts(request, includeInactive);
        var productIds = products.content().stream()
                .map(com.easadv.enterpriseorderplatform.catalog.application.contract.CatalogInventoryProduct::productId)
                .toList();
        var storedBalances = inventory.findBalances(productIds);
        var balances = products.content().stream()
                .map(product -> {
                    var balance = storedBalances.getOrDefault(product.productId(), new StockBalance(0, 0));
                    return new InventoryProductSnapshot(product.productId(), product.sku(),
                            product.description(), InventoryProductStatus.valueOf(product.status()), balance.onHand(),
                            balance.reserved(), balance.available());
                }).toList();
        return new InventoryProductPage(balances, products.page(), products.size(),
                products.totalElements(), products.totalPages());
    }
}
