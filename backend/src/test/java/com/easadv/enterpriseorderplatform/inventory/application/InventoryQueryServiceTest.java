package com.easadv.enterpriseorderplatform.inventory.application;

import com.easadv.enterpriseorderplatform.catalog.application.contract.CatalogInventoryDirectory;
import com.easadv.enterpriseorderplatform.catalog.application.contract.CatalogInventoryProduct;
import com.easadv.enterpriseorderplatform.catalog.application.contract.CatalogInventoryProductPage;
import com.easadv.enterpriseorderplatform.catalog.domain.ProductStatus;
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
        when(catalog.listProducts(any(CatalogProductPageRequest.class), eq(false)))
                .thenReturn(new CatalogInventoryProductPage(List.of(
                        new CatalogInventoryProduct(first, "SKU-1", "First product", ProductStatus.ACTIVE),
                        new CatalogInventoryProduct(second, "SKU-2", "Second product", ProductStatus.ACTIVE)),
                        0, 20, 2, 1));
        when(store.findBalances(List.of(first, second)))
                .thenReturn(Map.of(first, new StockBalance(12, 3)));

        InventoryQueryService service = new InventoryQueryService(store, catalog);
        InventoryProductPage page = service.list(0, 20, "sku", "ASC", false);

        assertEquals(2, page.content().size());
        assertEquals(first, page.content().get(0).productId());
        assertEquals("SKU-1", page.content().get(0).sku());
        assertEquals("First product", page.content().get(0).description());
        assertEquals(ProductStatus.ACTIVE, page.content().get(0).status());
        assertEquals(9, page.content().get(0).available());
        assertEquals(second, page.content().get(1).productId());
        assertEquals(0, page.content().get(1).available());
        verify(catalog).listProducts(any(CatalogProductPageRequest.class), eq(false));
        verify(store).findBalances(List.of(first, second));
    }

    @Test
    void rejectsInvalidPageAndSortParameters() {
        InventoryStore store = mock(InventoryStore.class);
        CatalogInventoryDirectory catalog = mock(CatalogInventoryDirectory.class);
        InventoryQueryService service = new InventoryQueryService(store, catalog);

        assertThrows(IllegalArgumentException.class, () -> service.list(-1, 20, "sku", "ASC", false));
        assertThrows(IllegalArgumentException.class, () -> service.list(0, 101, "sku", "ASC", false));
        assertThrows(IllegalArgumentException.class, () -> service.list(0, 20, "arbitrary", "ASC", false));
        verifyNoInteractions(catalog, store);
    }
}
