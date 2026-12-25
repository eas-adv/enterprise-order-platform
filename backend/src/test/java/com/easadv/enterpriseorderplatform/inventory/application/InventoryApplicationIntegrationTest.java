package com.easadv.enterpriseorderplatform.inventory.application;

import com.easadv.enterpriseorderplatform.catalog.application.ProductApplicationService;
import com.easadv.enterpriseorderplatform.catalog.application.contract.CatalogInventoryDirectory;
import com.easadv.enterpriseorderplatform.catalog.application.contract.CatalogProductPageRequest;
import com.easadv.enterpriseorderplatform.audit.application.AuditRecorder;
import com.easadv.enterpriseorderplatform.inventory.domain.StockAdjustmentReason;
import com.easadv.enterpriseorderplatform.inventory.domain.InsufficientAvailableStockException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class InventoryApplicationIntegrationTest {
    private static final String ISSUER = "http://localhost:8081/realms/enterprise-order-platform";

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:19.0-alpine3.25")
            .withDatabaseName("enterprise_order_platform")
            .withUsername("eop_test")
            .withPassword("eop_test_password");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @TestConfiguration
    static class TestActors {
        @Bean
        @Primary
        InventoryActorProvider testInventoryActorProvider() {
            return () -> new InventoryActor(ISSUER, "inventory-test-actor");
        }
    }

    @Autowired InventoryApplicationService inventory;
    @Autowired ProductApplicationService products;
    @Autowired CatalogInventoryDirectory catalogInventory;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mockMvc;

    private UUID product() {
        return products.create("INV-" + UUID.randomUUID(), "Inventory test product",
                new BigDecimal("10.00"), new com.easadv.enterpriseorderplatform.catalog.application.ProductActor(
                        ISSUER, "catalog-test-actor")).id();
    }

    @Test
    void missingBalanceReadsAsZeroAndOpeningCreatesAuditedBalance() {
        UUID productId = product();
        assertEquals(new StockBalanceSnapshot(productId, 0, 0, 0), inventory.getAvailability(productId));
        var opened = inventory.openBalance(productId, 25, "Initial count");
        assertEquals(new StockBalanceSnapshot(productId, 25, 0, 25), opened);
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM inventory.stock_adjustment
                WHERE product_id=? AND reason_code='OPENING_BALANCE'
                """, Integer.class, productId));
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM audit.audit_record
                WHERE aggregate_id=? AND action='STOCK_OPENING_BALANCE_CREATED'
                """, Integer.class, productId));
    }

    @Test
    void openingIsRequiredBeforeOtherAdjustmentsAndReservation() {
        UUID productId = product();
        assertThrows(IllegalStateException.class, () -> inventory.adjust(
                new StockAdjustmentCommand(productId, 5, StockAdjustmentReason.RECEIPT, null)));
        assertThrows(IllegalStateException.class, () -> inventory.reserveForOrder(UUID.randomUUID(),
                List.of(new StockReservationLine(productId, 1))));
        assertEquals(new StockBalanceSnapshot(productId, 0, 0, 0), inventory.getAvailability(productId));
    }

    @Test
    void adjustmentsRespectReasonSignAndNeverConsumeReservedStock() {
        UUID productId = product();
        inventory.openBalance(productId, 100, null);
        inventory.reserveForOrder(UUID.randomUUID(), List.of(new StockReservationLine(productId, 30)));
        assertThrows(InsufficientAvailableStockException.class, () -> inventory.adjust(
                new StockAdjustmentCommand(productId, -71, StockAdjustmentReason.DAMAGE, null)));
        var adjusted = inventory.adjust(
                new StockAdjustmentCommand(productId, -70, StockAdjustmentReason.DAMAGE, "Damaged"));
        assertEquals(new StockBalanceSnapshot(productId, 30, 30, 0), adjusted);
        assertThrows(IllegalArgumentException.class, () -> new StockAdjustmentCommand(
                productId, 1, StockAdjustmentReason.LOSS, null));
    }

    @Test
    void reservationConsumptionAndReleaseUpdateBalancesExactlyOnce() {
        UUID first = product();
        UUID second = product();
        inventory.openBalance(first, 10, null);
        inventory.openBalance(second, 20, null);
        UUID order = UUID.randomUUID();
        inventory.reserveForOrder(order, List.of(
                new StockReservationLine(second, 5), new StockReservationLine(first, 3)));
        assertEquals(new StockBalanceSnapshot(first, 10, 3, 7), inventory.getAvailability(first));
        inventory.consumeOrderReservations(order);
        assertEquals(new StockBalanceSnapshot(first, 7, 0, 7), inventory.getAvailability(first));
        assertThrows(IllegalStateException.class, () -> inventory.consumeOrderReservations(order));

        UUID releaseOrder = UUID.randomUUID();
        inventory.reserveForOrder(releaseOrder, List.of(new StockReservationLine(second, 4)));
        inventory.releaseOrderReservations(releaseOrder);
        assertEquals(new StockBalanceSnapshot(second, 15, 0, 15), inventory.getAvailability(second));
        assertThrows(IllegalStateException.class, () -> inventory.releaseOrderReservations(releaseOrder));
    }

    @Test
    void oneReservationBatchPerOrderEvenAfterTerminalState() {
        UUID productId = product();
        inventory.openBalance(productId, 10, null);
        UUID order = UUID.randomUUID();
        inventory.reserveForOrder(order, List.of(new StockReservationLine(productId, 2)));
        inventory.releaseOrderReservations(order);
        assertThrows(RuntimeException.class, () -> inventory.reserveForOrder(order,
                List.of(new StockReservationLine(productId, 1))));
    }

    @Test
    void insufficientMultiProductReservationRollsBackEveryProduct() {
        UUID first = product();
        UUID second = product();
        inventory.openBalance(first, 10, null);
        inventory.openBalance(second, 2, null);
        UUID order = UUID.randomUUID();
        assertThrows(InsufficientAvailableStockException.class, () -> inventory.reserveForOrder(order, List.of(
                new StockReservationLine(first, 5), new StockReservationLine(second, 3))));
        assertEquals(new StockBalanceSnapshot(first, 10, 0, 10), inventory.getAvailability(first));
        assertEquals(new StockBalanceSnapshot(second, 2, 0, 2), inventory.getAvailability(second));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory.stock_reservation WHERE order_id=?",
                Integer.class, order));
    }

    @Test
    void concurrentReservationsCannotOversellFinalUnits() throws Exception {
        UUID productId = product();
        inventory.openBalance(productId, 10, null);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Boolean> reserve = () -> {
                start.await();
                try {
                    inventory.reserveForOrder(UUID.randomUUID(),
                            List.of(new StockReservationLine(productId, 7)));
                    return true;
                } catch (InsufficientAvailableStockException expected) {
                    return false;
                }
            };
            Future<Boolean> first = pool.submit(reserve);
            Future<Boolean> second = pool.submit(reserve);
            start.countDown();
            int successes = (first.get(20, TimeUnit.SECONDS) ? 1 : 0)
                    + (second.get(20, TimeUnit.SECONDS) ? 1 : 0);
            assertEquals(1, successes);
            assertEquals(new StockBalanceSnapshot(productId, 10, 7, 3), inventory.getAvailability(productId));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void inventoryOperatorCanOpenStockAndCustomerCannotAdjust() throws Exception {
        UUID productId = product();
        mockMvc.perform(post("/api/inventory/products/{id}/opening-balance", productId)
                        .with(jwt().jwt(token -> token.claim("iss", ISSUER).subject("operator-api"))
                                .authorities(new SimpleGrantedAuthority("ROLE_INVENTORY_OPERATOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":12,\"note\":\"Initial count\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.onHand").value(12))
                .andExpect(jsonPath("$.reserved").value(0))
                .andExpect(jsonPath("$.available").value(12));

        UUID anotherProduct = product();
        mockMvc.perform(post("/api/inventory/products/{id}/opening-balance", anotherProduct)
                        .with(jwt().jwt(token -> token.claim("iss", ISSUER).subject("customer-api"))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":5}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void anyAuthenticatedRoleCanReadBalance() throws Exception {
        UUID productId = product();
        mockMvc.perform(get("/api/inventory/products/{id}", productId)
                        .with(jwt().jwt(token -> token.claim("iss", ISSUER).subject("customer-api"))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productId").value(productId.toString()))
                .andExpect(jsonPath("$.available").value(0));
    }

    @Test
    void auditFailureRollsBackAdjustmentAndBalance() {
        UUID productId = product();
        inventory.openBalance(productId, 20, null);
        jdbc.execute("""
                CREATE OR REPLACE FUNCTION audit.reject_inventory_adjustment() RETURNS trigger
                LANGUAGE plpgsql AS $func$
                BEGIN
                    IF NEW.action = 'STOCK_ADJUSTED' THEN
                        RAISE EXCEPTION 'simulated inventory audit failure';
                    END IF;
                    RETURN NEW;
                END;
                $func$
                """);
        jdbc.execute("""
                CREATE TRIGGER trg_test_reject_inventory_adjustment
                BEFORE INSERT ON audit.audit_record
                FOR EACH ROW EXECUTE FUNCTION audit.reject_inventory_adjustment()
                """);
        try {
            assertThrows(RuntimeException.class, () -> inventory.adjust(
                    new StockAdjustmentCommand(productId, 5, StockAdjustmentReason.RECEIPT, null)));
            assertEquals(new StockBalanceSnapshot(productId, 20, 0, 20), inventory.getAvailability(productId));
            assertEquals(0, jdbc.queryForObject("""
                    SELECT COUNT(*) FROM inventory.stock_adjustment
                    WHERE product_id=? AND reason_code='RECEIPT'
                    """, Integer.class, productId));
        } finally {
            jdbc.execute("DROP TRIGGER IF EXISTS trg_test_reject_inventory_adjustment ON audit.audit_record");
            jdbc.execute("DROP FUNCTION IF EXISTS audit.reject_inventory_adjustment()");
        }
    }
    @Test
    void inventoryProductListIsAuthenticatedPaginatedAndIncludesZeroBalances() throws Exception {
        long existingProducts = catalogInventory.listProducts(
                new CatalogProductPageRequest(0, 100, "sku", "ASC"), false).totalElements();
        UUID first = product();
        UUID second = product();
        inventory.openBalance(first, 8, null);
        long expectedTotal = existingProducts + 2;

        mockMvc.perform(get("/api/inventory/products?page=0&size=1&sortBy=sku&direction=ASC")
                        .with(jwt().jwt(token -> token.claim("iss", ISSUER).subject("customer-list"))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalElements").value(expectedTotal))
                .andExpect(jsonPath("$.totalPages").value(expectedTotal))
                .andExpect(jsonPath("$.content.length()").value(1));

        String pageBody = mockMvc.perform(get("/api/inventory/products?page=0&size=100&sortBy=sku&direction=ASC")
                        .with(jwt().jwt(token -> token.claim("iss", ISSUER).subject("customer-list-all"))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(expectedTotal))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertTrue(pageBody.contains("\"productId\":\"" + first + "\""));
        assertTrue(pageBody.contains("\"productId\":\"" + second + "\""));
        assertTrue(pageBody.contains("\"description\":\"Inventory test product\",\"status\":\"ACTIVE\",\"onHand\":8,\"reserved\":0,\"available\":8"));
        assertTrue(pageBody.contains("\"description\":\"Inventory test product\",\"status\":\"ACTIVE\",\"onHand\":0,\"reserved\":0,\"available\":0"));
        assertTrue(pageBody.contains("\"productId\":\"" + second
                + "\",\"onHand\":0,\"reserved\":0,\"available\":0"));
    }

    @Test
    void inactiveProductMetadataIsVisibleOnlyToInventoryOperatorsAndAdministrators() throws Exception {
        UUID inactive = product();
        products.changeStatus(inactive, com.easadv.enterpriseorderplatform.catalog.domain.ProductStatus.INACTIVE,
                new com.easadv.enterpriseorderplatform.catalog.application.ProductActor(ISSUER, "catalog-admin"));

        mockMvc.perform(get("/api/inventory/products?includeInactive=true")
                        .with(jwt().jwt(token -> token.claim("iss", ISSUER).subject("customer-inactive"))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isForbidden());

        String customerBody = mockMvc.perform(get("/api/inventory/products")
                        .with(jwt().jwt(token -> token.claim("iss", ISSUER).subject("customer-active-only"))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertFalse(customerBody.contains(inactive.toString()));

        String operatorBody = mockMvc.perform(get("/api/inventory/products?includeInactive=true")
                        .with(jwt().jwt(token -> token.claim("iss", ISSUER).subject("inventory-inactive"))
                                .authorities(new SimpleGrantedAuthority("ROLE_INVENTORY_OPERATOR"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(operatorBody.contains("\"status\":\"INACTIVE\""));
        assertTrue(operatorBody.contains("\\"status\\":\\"INACTIVE\\""));
    }

    @Test
    void unknownCatalogProductReturnsNotFoundForReadAndOpening() throws Exception {
        UUID unknown = UUID.randomUUID();
        mockMvc.perform(get("/api/inventory/products/{id}", unknown)
                        .with(jwt().jwt(token -> token.claim("iss", ISSUER).subject("customer-unknown"))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("inventory-product-not-found"));

        mockMvc.perform(post("/api/inventory/products/{id}/opening-balance", unknown)
                        .with(jwt().jwt(token -> token.claim("iss", ISSUER).subject("operator-unknown"))
                                .authorities(new SimpleGrantedAuthority("ROLE_INVENTORY_OPERATOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":5}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("inventory-product-not-found"));
    }


    @Test
    void concurrentOpeningAttemptsCreateExactlyOneOpeningMovement() throws Exception {
        UUID productId = product();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Boolean> open = () -> {
                start.await();
                try {
                    inventory.openBalance(productId, 5, "Concurrent opening");
                    return true;
                } catch (IllegalStateException expected) {
                    return false;
                }
            };
            Future<Boolean> first = pool.submit(open);
            Future<Boolean> second = pool.submit(open);
            start.countDown();
            int successes = (first.get(20, TimeUnit.SECONDS) ? 1 : 0)
                    + (second.get(20, TimeUnit.SECONDS) ? 1 : 0);
            assertEquals(1, successes);
            assertEquals(1, jdbc.queryForObject("""
                    SELECT COUNT(*) FROM inventory.stock_adjustment
                    WHERE product_id=? AND reason_code='OPENING_BALANCE'
                    """, Integer.class, productId));
            assertEquals(1, jdbc.queryForObject("""
                    SELECT COUNT(*) FROM audit.audit_record
                    WHERE aggregate_id=? AND action='STOCK_OPENING_BALANCE_CREATED'
                    """, Integer.class, productId));
            assertTrue(inventory.getAvailability(productId).onHand() == 5);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void adjustmentRacingReservationPreservesBalanceInvariants() throws Exception {
        UUID productId = product();
        inventory.openBalance(productId, 10, null);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> adjustment = pool.submit(() -> {
                start.await();
                try {
                    inventory.adjust(new StockAdjustmentCommand(
                            productId, -6, StockAdjustmentReason.DAMAGE, "Concurrent damage"));
                    return true;
                } catch (InsufficientAvailableStockException expected) {
                    return false;
                }
            });
            Future<Boolean> reservation = pool.submit(() -> {
                start.await();
                try {
                    inventory.reserveForOrder(UUID.randomUUID(),
                            List.of(new StockReservationLine(productId, 7)));
                    return true;
                } catch (InsufficientAvailableStockException expected) {
                    return false;
                }
            });
            start.countDown();
            boolean adjustmentWon = adjustment.get(20, TimeUnit.SECONDS);
            boolean reservationWon = reservation.get(20, TimeUnit.SECONDS);
            assertNotEquals(adjustmentWon, reservationWon);
            StockBalanceSnapshot balance = inventory.getAvailability(productId);
            if (adjustmentWon) {
                assertEquals(new StockBalanceSnapshot(productId, 4, 0, 4), balance);
            } else {
                assertEquals(new StockBalanceSnapshot(productId, 10, 7, 3), balance);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void consumeRacingReleaseAllowsExactlyOneTerminalTransition() throws Exception {
        UUID productId = product();
        inventory.openBalance(productId, 10, null);
        UUID orderId = UUID.randomUUID();
        inventory.reserveForOrder(orderId, List.of(new StockReservationLine(productId, 7)));
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> consume = pool.submit(() -> {
                start.await();
                try {
                    inventory.consumeOrderReservations(orderId);
                    return true;
                } catch (IllegalStateException expected) {
                    return false;
                }
            });
            Future<Boolean> release = pool.submit(() -> {
                start.await();
                try {
                    inventory.releaseOrderReservations(orderId);
                    return true;
                } catch (IllegalStateException expected) {
                    return false;
                }
            });
            start.countDown();
            boolean consumed = consume.get(20, TimeUnit.SECONDS);
            boolean released = release.get(20, TimeUnit.SECONDS);
            assertNotEquals(consumed, released);
            String status = jdbc.queryForObject(
                    "SELECT status FROM inventory.stock_reservation WHERE order_id=?",
                    String.class, orderId);
            assertEquals(consumed ? "CONSUMED" : "RELEASED", status);
            assertEquals(consumed
                    ? new StockBalanceSnapshot(productId, 3, 0, 3)
                    : new StockBalanceSnapshot(productId, 10, 0, 10),
                    inventory.getAvailability(productId));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void concurrentMultiProductReservationsUseDeterministicLockOrder() throws Exception {
        UUID firstProduct = product();
        UUID secondProduct = product();
        inventory.openBalance(firstProduct, 10, null);
        inventory.openBalance(secondProduct, 10, null);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> forward = pool.submit(() -> {
                start.await();
                inventory.reserveForOrder(UUID.randomUUID(), List.of(
                        new StockReservationLine(firstProduct, 4),
                        new StockReservationLine(secondProduct, 4)));
                return null;
            });
            Future<?> reverse = pool.submit(() -> {
                start.await();
                inventory.reserveForOrder(UUID.randomUUID(), List.of(
                        new StockReservationLine(secondProduct, 4),
                        new StockReservationLine(firstProduct, 4)));
                return null;
            });
            start.countDown();
            forward.get(20, TimeUnit.SECONDS);
            reverse.get(20, TimeUnit.SECONDS);
            assertEquals(new StockBalanceSnapshot(firstProduct, 10, 8, 2),
                    inventory.getAvailability(firstProduct));
            assertEquals(new StockBalanceSnapshot(secondProduct, 10, 8, 2),
                    inventory.getAvailability(secondProduct));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void auditFailureRollsBackOpeningMovementAndBalance() {
        UUID productId = product();
        installInventoryAuditFailure("STOCK_OPENING_BALANCE_CREATED");
        try {
            assertThrows(RuntimeException.class, () -> inventory.openBalance(productId, 12, null));
            assertEquals(new StockBalanceSnapshot(productId, 0, 0, 0), inventory.getAvailability(productId));
            assertEquals(0, jdbc.queryForObject("""
                    SELECT COUNT(*) FROM inventory.stock_adjustment WHERE product_id=?
                    """, Integer.class, productId));
            assertEquals(0, jdbc.queryForObject("""
                    SELECT COUNT(*) FROM audit.audit_record
                    WHERE aggregate_id=? AND action='STOCK_OPENING_BALANCE_CREATED'
                    """, Integer.class, productId));
        } finally {
            removeInventoryAuditFailure();
        }
    }

    @Test
    void auditFailureRollsBackReservationAndEveryReservedQuantity() {
        UUID productId = product();
        inventory.openBalance(productId, 10, null);
        UUID orderId = UUID.randomUUID();
        installInventoryAuditFailure("STOCK_RESERVED");
        try {
            assertThrows(RuntimeException.class, () -> inventory.reserveForOrder(orderId,
                    List.of(new StockReservationLine(productId, 4))));
            assertEquals(new StockBalanceSnapshot(productId, 10, 0, 10), inventory.getAvailability(productId));
            assertEquals(0, jdbc.queryForObject("""
                    SELECT COUNT(*) FROM inventory.stock_reservation WHERE order_id=?
                    """, Integer.class, orderId));
            assertEquals(0, jdbc.queryForObject("""
                    SELECT COUNT(*) FROM audit.audit_record
                    WHERE action='STOCK_RESERVED' AND details LIKE ?
                    """, Integer.class, "%orderId=" + orderId + "%"));
        } finally {
            removeInventoryAuditFailure();
        }
    }

    @Test
    void auditFailureRollsBackConsumptionAndKeepsReservationReserved() {
        UUID productId = product();
        inventory.openBalance(productId, 10, null);
        UUID orderId = UUID.randomUUID();
        inventory.reserveForOrder(orderId, List.of(new StockReservationLine(productId, 4)));
        installInventoryAuditFailure("STOCK_RESERVATION_CONSUMED");
        try {
            assertThrows(RuntimeException.class, () -> inventory.consumeOrderReservations(orderId));
            assertEquals(new StockBalanceSnapshot(productId, 10, 4, 6), inventory.getAvailability(productId));
            assertEquals("RESERVED", jdbc.queryForObject(
                    "SELECT status FROM inventory.stock_reservation WHERE order_id=?",
                    String.class, orderId));
        } finally {
            removeInventoryAuditFailure();
        }
    }

    @Test
    void auditFailureRollsBackReleaseAndKeepsReservationReserved() {
        UUID productId = product();
        inventory.openBalance(productId, 10, null);
        UUID orderId = UUID.randomUUID();
        inventory.reserveForOrder(orderId, List.of(new StockReservationLine(productId, 4)));
        installInventoryAuditFailure("STOCK_RESERVATION_RELEASED");
        try {
            assertThrows(RuntimeException.class, () -> inventory.releaseOrderReservations(orderId));
            assertEquals(new StockBalanceSnapshot(productId, 10, 4, 6), inventory.getAvailability(productId));
            assertEquals("RESERVED", jdbc.queryForObject(
                    "SELECT status FROM inventory.stock_reservation WHERE order_id=?",
                    String.class, orderId));
        } finally {
            removeInventoryAuditFailure();
        }
    }

    @Test
    void inventoryApiRejectsInvalidAdjustmentSignsAndZeroWithProblemDetails() throws Exception {
        UUID productId = product();
        inventory.openBalance(productId, 10, null);
        var operator = jwt().jwt(token -> token.claim("iss", ISSUER).subject("operator-validation"))
                .authorities(new SimpleGrantedAuthority("ROLE_INVENTORY_OPERATOR"));

        for (String body : List.of(
                "{\"delta\":0,\"reasonCode\":\"COUNT_CORRECTION\"}",
                "{\"delta\":2,\"reasonCode\":\"DAMAGE\"}",
                "{\"delta\":-2,\"reasonCode\":\"RECEIPT\"}",
                "{\"delta\":1,\"reasonCode\":\"OPENING_BALANCE\"}",
                "{\"delta\":1,\"reasonCode\":\"NOT_A_REASON\"}")) {
            mockMvc.perform(post("/api/inventory/products/{id}/adjustments", productId)
                            .with(operator)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("invalid-inventory-request"))
                    .andExpect(jsonPath("$.status").value(400));
        }

        mockMvc.perform(post("/api/inventory/products/{id}/opening-balance", productId)
                        .with(operator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid-inventory-request"));
        assertEquals(new StockBalanceSnapshot(productId, 10, 0, 10), inventory.getAvailability(productId));
    }

    @Test
    void stockAdjustmentHistoryIsAppendOnlyAtDatabaseLevel() {
        UUID productId = product();
        inventory.openBalance(productId, 5, null);
        assertThrows(RuntimeException.class, () -> jdbc.update("""
                UPDATE inventory.stock_adjustment SET note='tampered' WHERE product_id=?
                """, productId));
        assertThrows(RuntimeException.class, () -> jdbc.update("""
                DELETE FROM inventory.stock_adjustment WHERE product_id=?
                """, productId));
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM inventory.stock_adjustment WHERE product_id=?
                """, Integer.class, productId));
    }

    private void installInventoryAuditFailure(String action) {
        jdbc.execute("""
                CREATE OR REPLACE FUNCTION audit.reject_inventory_operation() RETURNS trigger
                LANGUAGE plpgsql AS $func$
                BEGIN
                    IF NEW.action = '%s' THEN
                        RAISE EXCEPTION 'simulated inventory audit failure';
                    END IF;
                    RETURN NEW;
                END;
                $func$
                """.formatted(action));
        jdbc.execute("""
                CREATE TRIGGER trg_test_reject_inventory_operation
                BEFORE INSERT ON audit.audit_record
                FOR EACH ROW EXECUTE FUNCTION audit.reject_inventory_operation()
                """);
    }

    private void removeInventoryAuditFailure() {
        jdbc.execute("DROP TRIGGER IF EXISTS trg_test_reject_inventory_operation ON audit.audit_record");
        jdbc.execute("DROP FUNCTION IF EXISTS audit.reject_inventory_operation()");
    }



    @Test
    void inventoryApiRejectsInvalidPaginationAndSortWithProblemDetails() throws Exception {
        var customer = jwt().jwt(token -> token.claim("iss", ISSUER).subject("customer-pagination"))
                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"));
        for (String query : List.of(
                "?page=-1",
                "?size=101",
                "?sortBy=internalTable",
                "?direction=SIDEWAYS")) {
            mockMvc.perform(get("/api/inventory/products" + query).with(customer))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("invalid-inventory-request"))
                    .andExpect(jsonPath("$.status").value(400));
        }
    }

    @Test
    void databaseConstraintsRejectNegativeAndOverReservedBalances() {
        UUID productId = product();
        inventory.openBalance(productId, 5, null);
        assertThrows(RuntimeException.class, () -> jdbc.update("""
                UPDATE inventory.stock_balance SET on_hand=-1 WHERE product_id=?
                """, productId));
        assertThrows(RuntimeException.class, () -> jdbc.update("""
                UPDATE inventory.stock_balance SET reserved=6 WHERE product_id=?
                """, productId));
        assertEquals(new StockBalanceSnapshot(productId, 5, 0, 5), inventory.getAvailability(productId));
    }

}
