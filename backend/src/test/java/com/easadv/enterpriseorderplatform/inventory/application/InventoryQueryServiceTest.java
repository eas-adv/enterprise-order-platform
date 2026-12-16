package com.easadv.enterpriseorderplatform.inventory.application;

import com.easadv.enterpriseorderplatform.catalog.application.contract.CatalogInventoryDirectory;
import com.easadv.enterpriseorderplatform.catalog.application.contract.CatalogProductIdPage;
import com.easadv.enterpriseorderplatform.catalog.application.contract.CatalogProductPageRequest;
import com.easadv.enterpriseorderplatform.inventory.domain.StockBalance;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InventoryQueryServiceTest {

    @Test
    void unknownCatalogProductIsNotReportedAsZeroStock() {
        InventoryStore store = mock(InventoryStore.class);
        CatalogInventoryDirectory catalog = mock(CatalogInventoryDirectory.class);
        UUID productId = UUID.randomUUID();
        when(catalog.exists(productId)).thenReturn(false);

        InventoryQueryService service = new InventoryQueryService(store, catalog);

        assertThrows(UnknownInventoryProductException.class, () -> service.getAvailability(productId));
        verifyNoInteractions(store);
    }

    @Test
    void existingProductWithoutBalanceReturnsZeroStock() {
        InventoryStore store = mock(InventoryStore.class);
        CatalogInventoryDirectory catalog = mock(CatalogInventoryDirectory.class);
        UUID productId = UUID.randomUUID();
        when(catalog.exists(productId)).thenReturn(true);
        when(store.findBalance(productId)).thenReturn(new StockBalance(0, 0));

        InventoryQueryService service = new InventoryQueryService(store, catalog);

        assertEquals(new StockBalanceSnapshot(productId, 0, 0, 0), service.getAvailability(productId));
    }

    @Test
    void paginatedListUsesOnlyCatalogIdsAndReturnsZeroForProductsWithoutBalance() {
        InventoryStore store = mock(InventoryStore.class);
        CatalogInventoryDirectory catalog = mock(CatalogInventoryDirectory.class);
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        when(catalog.listProductIds(any(CatalogProductPageRequest.class)))
                .thenReturn(new CatalogProductIdPage(List.of(first, second), 0, 20, 2, 1));
        when(store.findBalances(List.of(first, second)))
                .thenReturn(Map.of(first, new StockBalance(12, 3)));

        InventoryQueryService service = new InventoryQueryService(store, catalog);
        InventoryProductPage page = service.list(0, 20, "sku", "ASC");

        assertEquals(2, page.content().size());
        assertEquals(new StockBalanceSnapshot(first, 12, 3, 9), page.content().get(0));
        assertEquals(new StockBalanceSnapshot(second, 0, 0, 0), page.content().get(1));
        verify(catalog).listProductIds(any(CatalogProductPageRequest.class));
        verify(store).findBalances(List.of(first, second));
    }

    @Test
    void rejectsInvalidPageAndSortParameters() {
        InventoryStore store = mock(InventoryStore.class);
        CatalogInventoryDirectory catalog = mock(CatalogInventoryDirectory.class);
        InventoryQueryService service = new InventoryQueryService(store, catalog);

        assertThrows(IllegalArgumentException.class, () -> service.list(-1, 20, "sku", "ASC"));
        assertThrows(IllegalArgumentException.class, () -> service.list(0, 101, "sku", "ASC"));
        assertThrows(IllegalArgumentException.class, () -> service.list(0, 20, "arbitrary", "ASC"));
        verifyNoInteractions(catalog, store);
    }
}
