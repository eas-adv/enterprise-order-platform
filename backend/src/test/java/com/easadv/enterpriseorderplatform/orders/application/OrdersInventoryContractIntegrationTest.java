package com.easadv.enterpriseorderplatform.orders.application;

import com.easadv.enterpriseorderplatform.audit.application.AuditEvent;
import com.easadv.enterpriseorderplatform.audit.application.AuditRecorder;
import com.easadv.enterpriseorderplatform.catalog.application.contract.OrderProductSnapshot;
import com.easadv.enterpriseorderplatform.catalog.application.contract.ProductOrderDirectory;
import com.easadv.enterpriseorderplatform.customers.application.contract.CustomerOrderDirectory;
import com.easadv.enterpriseorderplatform.customers.application.contract.OrderCustomerSnapshot;
import com.easadv.enterpriseorderplatform.identity.application.contract.CustomerIdentityLookup;
import com.easadv.enterpriseorderplatform.inventory.application.InventoryApplicationService;
import com.easadv.enterpriseorderplatform.inventory.application.contract.OrderInventoryConflictException;
import com.easadv.enterpriseorderplatform.orders.domain.FulfillmentMethod;
import com.easadv.enterpriseorderplatform.orders.domain.OrderCancellationReason;
import com.easadv.enterpriseorderplatform.processing.application.ProcessingApplicationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles("test")
@Testcontainers
class OrdersInventoryContractIntegrationTest {
    private static final String ISSUER = "https://issuer.example/realm";
    private static final String SUBJECT = "inventory-contract-customer";
    private static final UUID CUSTOMER_ID = UUID.fromString("10000000-0000-0000-0000-000000000002");
    private static final UUID PRODUCT_ID = UUID.fromString("20000000-0000-0000-0000-000000000002");

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:19.0-alpine3.25")
            .withDatabaseName("enterprise_order_platform")
            .withUsername("eop_test")
            .withPassword("eop_test_password");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired OrderPlacementService orders;
    @Autowired InventoryApplicationService inventory;
    @Autowired ProcessingApplicationService processing;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean CustomerIdentityLookup identities;
    @MockitoBean CustomerOrderDirectory customers;
    @MockitoBean ProductOrderDirectory products;
    @MockitoBean AuditRecorder audit;

    @BeforeEach
    void prepareDatabaseAndJwtActor() {
        jdbc.execute("""
                TRUNCATE TABLE processing.fulfillment_completion,
                    inventory.stock_reservation_line, inventory.stock_reservation,
                    inventory.stock_adjustment, inventory.stock_balance,
                    orders.order_line, orders.order_header, orders.idempotency_record
                """);
        jdbc.update("DELETE FROM catalog.product WHERE id = ?", PRODUCT_ID);
        jdbc.update("""
                INSERT INTO catalog.product
                    (id, sku, description, price, currency, status, created_at, updated_at)
                VALUES (?, 'SKU-ORDER-INVENTORY', 'Order inventory contract product',
                        12.50, 'BRL', 'ACTIVE', now(), now())
                """, PRODUCT_ID);

        Jwt jwt = Jwt.withTokenValue("integration-test-token")
                .header("alg", "none")
                .issuer(ISSUER)
                .subject(SUBJECT)
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(
                        jwt, List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER"))));

        when(identities.findCustomerId(ISSUER, SUBJECT)).thenReturn(Optional.of(CUSTOMER_ID));
        when(customers.getOrderEligibleCustomer(CUSTOMER_ID)).thenReturn(
                new OrderCustomerSnapshot(CUSTOMER_ID, "Inventory Contract Customer", "12345678901"));
        when(products.getOrderEligibleProduct(PRODUCT_ID)).thenReturn(
                new OrderProductSnapshot(PRODUCT_ID, "SKU-ORDER-INVENTORY", "Order inventory contract product",
                        new BigDecimal("12.50"), "BRL"));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void orderPlacementUsesRealInventoryContractAndReservesStock() {
        inventory.openBalance(PRODUCT_ID, 5, "integration opening balance");

        String body = orders.place(ISSUER, SUBJECT, "inventory-contract-key", collection(3));

        assertTrue(body.contains("\"status\":\"CONFIRMED\""));
        assertEquals(5L, jdbc.queryForObject(
                "SELECT on_hand FROM inventory.stock_balance WHERE product_id = ?", Long.class, PRODUCT_ID));
        assertEquals(3L, jdbc.queryForObject(
                "SELECT reserved FROM inventory.stock_balance WHERE product_id = ?", Long.class, PRODUCT_ID));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM inventory.stock_reservation", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM inventory.stock_reservation_line", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM orders.order_header", Integer.class));
    }

    @Test
    void insufficientRealInventoryRollsBackOrderAndIdempotency() {
        inventory.openBalance(PRODUCT_ID, 2, "integration opening balance");

        assertThrows(OrderInventoryConflictException.class,
                () -> orders.place(ISSUER, SUBJECT, "inventory-insufficient-key", collection(3)));

        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM orders.order_header", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM orders.idempotency_record", Integer.class));
        assertEquals(0L, jdbc.queryForObject(
                "SELECT reserved FROM inventory.stock_balance WHERE product_id = ?", Long.class, PRODUCT_ID));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory.stock_reservation", Integer.class));
    }

    @Test
    void orderAuditFailureRollsBackRealInventoryReservationAndOrderTogether() {
        inventory.openBalance(PRODUCT_ID, 5, "integration opening balance");
        doAnswer(invocation -> {
            AuditEvent event = invocation.getArgument(0);
            if ("ORDER_CREATED".equals(event.action())) throw new IllegalStateException("simulated order audit outage");
            return null;
        }).when(audit).record(any(AuditEvent.class));

        assertThrows(IllegalStateException.class,
                () -> orders.place(ISSUER, SUBJECT, "inventory-audit-rollback-key", collection(2)));

        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM orders.order_header", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM orders.idempotency_record", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory.stock_reservation", Integer.class));
        assertEquals(0L, jdbc.queryForObject(
                "SELECT reserved FROM inventory.stock_balance WHERE product_id = ?", Long.class, PRODUCT_ID));
        assertEquals(5L, jdbc.queryForObject(
                "SELECT on_hand FROM inventory.stock_balance WHERE product_id = ?", Long.class, PRODUCT_ID));
    }

    @Test
    void customerCancellationReleasesRealInventoryReservationAtomically() {
        inventory.openBalance(PRODUCT_ID, 5, "cancellation integration opening balance");
        orders.place(ISSUER, SUBJECT, "inventory-cancel-key", collection(3));
        UUID orderId = jdbc.queryForObject("SELECT id FROM orders.order_header", UUID.class);

        orders.cancel(ISSUER, SUBJECT, orderId, true, false,
                OrderCancellationReason.CUSTOMER_REQUEST, "Customer requested cancellation");

        assertEquals("CANCELLED", jdbc.queryForObject(
                "SELECT status FROM orders.order_header WHERE id = ?", String.class, orderId));
        assertEquals("RELEASED", jdbc.queryForObject(
                "SELECT status FROM inventory.stock_reservation WHERE order_id = ?", String.class, orderId));
        assertEquals(0L, jdbc.queryForObject(
                "SELECT reserved FROM inventory.stock_balance WHERE product_id = ?", Long.class, PRODUCT_ID));
        assertEquals(5L, jdbc.queryForObject(
                "SELECT available FROM (SELECT on_hand - reserved AS available FROM inventory.stock_balance WHERE product_id = ?) s",
                Long.class, PRODUCT_ID));
        assertEquals("CUSTOMER_REQUEST", jdbc.queryForObject(
                "SELECT cancellation_reason FROM orders.order_header WHERE id = ?", String.class, orderId));
    }

    @Test
    void cancellationAuditFailureRollsBackOrderAndRealInventoryRelease() {
        inventory.openBalance(PRODUCT_ID, 5, "cancellation rollback opening balance");
        orders.place(ISSUER, SUBJECT, "inventory-cancel-rollback-key", collection(2));
        UUID orderId = jdbc.queryForObject("SELECT id FROM orders.order_header", UUID.class);
        doAnswer(invocation -> {
            AuditEvent event = invocation.getArgument(0);
            if ("ORDER_CANCELLED".equals(event.action())) {
                throw new IllegalStateException("simulated cancellation audit outage");
            }
            return null;
        }).when(audit).record(any(AuditEvent.class));

        assertThrows(IllegalStateException.class, () -> orders.cancel(ISSUER, SUBJECT, orderId,
                true, false, OrderCancellationReason.CUSTOMER_REQUEST, null));

        assertEquals("CONFIRMED", jdbc.queryForObject(
                "SELECT status FROM orders.order_header WHERE id = ?", String.class, orderId));
        assertEquals("RESERVED", jdbc.queryForObject(
                "SELECT status FROM inventory.stock_reservation WHERE order_id = ?", String.class, orderId));
        assertEquals(2L, jdbc.queryForObject(
                "SELECT reserved FROM inventory.stock_balance WHERE product_id = ?", Long.class, PRODUCT_ID));
        assertEquals(3L, jdbc.queryForObject(
                "SELECT on_hand - reserved FROM inventory.stock_balance WHERE product_id = ?", Long.class, PRODUCT_ID));
    }

    @Test
    void cancelledOrderCannotStartProcessingAgain() {
        inventory.openBalance(PRODUCT_ID, 5, "cancelled start rejection opening balance");
        orders.place(ISSUER, SUBJECT, "cancelled-start-rejection-key", collection(1));
        UUID orderId = jdbc.queryForObject("SELECT id FROM orders.order_header", UUID.class);
        orders.cancel(ISSUER, SUBJECT, orderId, true, false,
                OrderCancellationReason.CUSTOMER_REQUEST, null);

        assertThrows(com.easadv.enterpriseorderplatform.orders.application.contract.OrderProcessingStartException.class,
                () -> processing.start(orderId, ISSUER, "fulfillment-operator-after-cancel"));
        assertEquals("CANCELLED", jdbc.queryForObject(
                "SELECT status FROM orders.order_header WHERE id = ?", String.class, orderId));
        assertEquals("RELEASED", jdbc.queryForObject(
                "SELECT status FROM inventory.stock_reservation WHERE order_id = ?", String.class, orderId));
    }

    @Test
    void processingStartTransitionsOrderAndPreservesInventoryReservation() {
        inventory.openBalance(PRODUCT_ID, 5, "processing start opening balance");
        orders.place(ISSUER, SUBJECT, "processing-start-key", collection(3));
        UUID orderId = jdbc.queryForObject("SELECT id FROM orders.order_header", UUID.class);

        processing.start(orderId, ISSUER, "fulfillment-operator-1");

        assertEquals("PROCESSING", jdbc.queryForObject(
                "SELECT status FROM orders.order_header WHERE id = ?", String.class, orderId));
        assertNotNull(jdbc.queryForObject(
                "SELECT processing_started_at FROM orders.order_header WHERE id = ?", java.sql.Timestamp.class, orderId));
        assertEquals(ISSUER, jdbc.queryForObject(
                "SELECT processing_started_by_issuer FROM orders.order_header WHERE id = ?", String.class, orderId));
        assertEquals("fulfillment-operator-1", jdbc.queryForObject(
                "SELECT processing_started_by_subject FROM orders.order_header WHERE id = ?", String.class, orderId));
        assertEquals("RESERVED", jdbc.queryForObject(
                "SELECT status FROM inventory.stock_reservation WHERE order_id = ?", String.class, orderId));
        assertEquals(3L, jdbc.queryForObject(
                "SELECT reserved FROM inventory.stock_balance WHERE product_id = ?", Long.class, PRODUCT_ID));
        verify(audit).record(argThat(event -> "ORDER_PROCESSING_STARTED".equals(event.action())
                && orderId.equals(event.aggregateId())
                && "fulfillment-operator-1".equals(event.actorSubject())));
    }

    @Test
    void processingStartAuditFailureRollsBackOrderTransition() {
        inventory.openBalance(PRODUCT_ID, 5, "processing start rollback opening balance");
        orders.place(ISSUER, SUBJECT, "processing-start-audit-failure-key", collection(2));
        UUID orderId = jdbc.queryForObject("SELECT id FROM orders.order_header", UUID.class);
        doAnswer(invocation -> {
            AuditEvent event = invocation.getArgument(0);
            if ("ORDER_PROCESSING_STARTED".equals(event.action())) {
                throw new IllegalStateException("simulated processing audit outage");
            }
            return null;
        }).when(audit).record(any(AuditEvent.class));

        assertThrows(IllegalStateException.class,
                () -> processing.start(orderId, ISSUER, "fulfillment-operator-2"));

        assertEquals("CONFIRMED", jdbc.queryForObject(
                "SELECT status FROM orders.order_header WHERE id = ?", String.class, orderId));
        assertNull(jdbc.queryForObject(
                "SELECT processing_started_at FROM orders.order_header WHERE id = ?", java.sql.Timestamp.class, orderId));
        assertEquals("RESERVED", jdbc.queryForObject(
                "SELECT status FROM inventory.stock_reservation WHERE order_id = ?", String.class, orderId));
        assertEquals(2L, jdbc.queryForObject(
                "SELECT reserved FROM inventory.stock_balance WHERE product_id = ?", Long.class, PRODUCT_ID));
    }

    @Test
    void competingProcessingStartRequestsAllowExactlyOneTransition() throws Exception {
        inventory.openBalance(PRODUCT_ID, 5, "processing start concurrency opening balance");
        orders.place(ISSUER, SUBJECT, "processing-start-race-key", collection(1));
        UUID orderId = jdbc.queryForObject("SELECT id FROM orders.order_header", UUID.class);
        java.util.concurrent.CountDownLatch ready = new java.util.concurrent.CountDownLatch(2);
        java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.Callable<Boolean> attempt = () -> {
                ready.countDown();
                if (!start.await(10, java.util.concurrent.TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out waiting to start competing requests");
                }
                try {
                    processing.start(orderId, ISSUER, Thread.currentThread().getName());
                    return true;
                } catch (com.easadv.enterpriseorderplatform.orders.application.contract.OrderProcessingStartException conflict) {
                    return false;
                }
            };
            var first = executor.submit(attempt);
            var second = executor.submit(attempt);
            assertTrue(ready.await(10, java.util.concurrent.TimeUnit.SECONDS));
            start.countDown();
            assertNotEquals(first.get(20, java.util.concurrent.TimeUnit.SECONDS),
                    second.get(20, java.util.concurrent.TimeUnit.SECONDS));
            assertEquals("PROCESSING", jdbc.queryForObject(
                    "SELECT status FROM orders.order_header WHERE id = ?", String.class, orderId));
            verify(audit, times(1)).record(argThat(event ->
                    "ORDER_PROCESSING_STARTED".equals(event.action())
                            && orderId.equals(event.aggregateId())));
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void confirmedOrderCannotSkipDirectlyToCompletion() {
        inventory.openBalance(PRODUCT_ID, 5, "confirmed completion rejection opening balance");
        orders.place(ISSUER, SUBJECT, "confirmed-completion-rejection-key", collection(1));
        UUID orderId = jdbc.queryForObject("SELECT id FROM orders.order_header", UUID.class);

        assertThrows(com.easadv.enterpriseorderplatform.orders.application.contract.OrderProcessingCompleteException.class,
                () -> processing.complete(orderId, ISSUER, "fulfillment-operator-premature", null));

        assertEquals("CONFIRMED", jdbc.queryForObject(
                "SELECT status FROM orders.order_header WHERE id = ?", String.class, orderId));
        assertEquals("RESERVED", jdbc.queryForObject(
                "SELECT status FROM inventory.stock_reservation WHERE order_id = ?", String.class, orderId));
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM processing.fulfillment_completion WHERE order_id = ?", Integer.class, orderId));
    }

    @Test
    void fulfillmentCompletionConsumesReservationAndPersistsImmutableEvidence() {
        inventory.openBalance(PRODUCT_ID, 5, "completion integration opening balance");
        orders.place(ISSUER, SUBJECT, "processing-complete-key", collection(3));
        UUID orderId = jdbc.queryForObject("SELECT id FROM orders.order_header", UUID.class);
        processing.start(orderId, ISSUER, "fulfillment-operator-completer");

        processing.complete(orderId, ISSUER, "fulfillment-operator-completer", "proof://delivery/123");

        assertEquals("COMPLETED", jdbc.queryForObject(
                "SELECT status FROM orders.order_header WHERE id = ?", String.class, orderId));
        assertEquals("CONSUMED", jdbc.queryForObject(
                "SELECT status FROM inventory.stock_reservation WHERE order_id = ?", String.class, orderId));
        assertEquals(2L, jdbc.queryForObject(
                "SELECT on_hand FROM inventory.stock_balance WHERE product_id = ?", Long.class, PRODUCT_ID));
        assertEquals(0L, jdbc.queryForObject(
                "SELECT reserved FROM inventory.stock_balance WHERE product_id = ?", Long.class, PRODUCT_ID));
        assertEquals("CUSTOMER_COLLECTION", jdbc.queryForObject(
                "SELECT fulfillment_method FROM processing.fulfillment_completion WHERE order_id = ?",
                String.class, orderId));
        assertEquals("proof://delivery/123", jdbc.queryForObject(
                "SELECT proof_reference FROM processing.fulfillment_completion WHERE order_id = ?",
                String.class, orderId));
        assertEquals("fulfillment-operator-completer", jdbc.queryForObject(
                "SELECT actor_subject FROM processing.fulfillment_completion WHERE order_id = ?",
                String.class, orderId));
        verify(audit).record(argThat(event -> "ORDER_COMPLETED".equals(event.action())
                && orderId.equals(event.aggregateId())));
    }

    @Test
    void cancellationRacingWithProcessingStartAllowsExactlyOneLifecycleTransition() throws Exception {
        inventory.openBalance(PRODUCT_ID, 5, "lifecycle race opening balance");
        orders.place(ISSUER, SUBJECT, "cancel-start-race-key", collection(2));
        UUID orderId = jdbc.queryForObject("SELECT id FROM orders.order_header", UUID.class);
        java.util.concurrent.CountDownLatch ready = new java.util.concurrent.CountDownLatch(2);
        java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.Callable<String> startProcessing = () -> {
                ready.countDown();
                if (!start.await(10, java.util.concurrent.TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out waiting to start lifecycle race");
                }
                Jwt workerJwt = Jwt.withTokenValue("lifecycle-race-token")
                        .header("alg", "none").issuer(ISSUER)
                        .subject("fulfillment-start-race").build();
                SecurityContextHolder.getContext().setAuthentication(
                        new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(
                                workerJwt, List.of(new SimpleGrantedAuthority("ROLE_FULFILLMENT_OPERATOR"))));
                try {
                    processing.start(orderId, ISSUER, "fulfillment-start-race");
                    return "PROCESSING";
                } catch (com.easadv.enterpriseorderplatform.orders.application.contract.OrderProcessingStartException conflict) {
                    return "CONFLICT";
                } finally {
                    SecurityContextHolder.clearContext();
                }
            };
            java.util.concurrent.Callable<String> cancelOrder = () -> {
                ready.countDown();
                if (!start.await(10, java.util.concurrent.TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out waiting to start lifecycle race");
                }
                Jwt workerJwt = Jwt.withTokenValue("lifecycle-race-token")
                        .header("alg", "none").issuer(ISSUER)
                        .subject("fulfillment-cancel-race").build();
                SecurityContextHolder.getContext().setAuthentication(
                        new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(
                                workerJwt, List.of(new SimpleGrantedAuthority("ROLE_FULFILLMENT_OPERATOR"))));
                try {
                    orders.cancel(ISSUER, "fulfillment-cancel-race", orderId, false, false,
                            OrderCancellationReason.OPERATIONAL_ISSUE, null);
                    return "CANCELLED";
                } catch (OrderLifecycleConflictException conflict) {
                    return "CONFLICT";
                } finally {
                    SecurityContextHolder.clearContext();
                }
            };
            var startFuture = executor.submit(startProcessing);
            var cancelFuture = executor.submit(cancelOrder);
            assertTrue(ready.await(10, java.util.concurrent.TimeUnit.SECONDS));
            start.countDown();
            String startResult = startFuture.get(20, java.util.concurrent.TimeUnit.SECONDS);
            String cancelResult = cancelFuture.get(20, java.util.concurrent.TimeUnit.SECONDS);
            assertTrue(startResult.equals("PROCESSING") ^ cancelResult.equals("CANCELLED"));
            String finalStatus = jdbc.queryForObject(
                    "SELECT status FROM orders.order_header WHERE id = ?", String.class, orderId);
            assertEquals(startResult.equals("PROCESSING") ? "PROCESSING" : "CANCELLED", finalStatus);
            String reservationStatus = jdbc.queryForObject(
                    "SELECT status FROM inventory.stock_reservation WHERE order_id = ?", String.class, orderId);
            assertEquals(finalStatus.equals("CANCELLED") ? "RELEASED" : "RESERVED", reservationStatus);
            assertEquals(finalStatus.equals("CANCELLED") ? 0L : 2L, jdbc.queryForObject(
                    "SELECT reserved FROM inventory.stock_balance WHERE product_id = ?", Long.class, PRODUCT_ID));
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void completionEvidenceCanBeReadByOwningCustomerAndHidesOtherCustomers() {
        inventory.openBalance(PRODUCT_ID, 5, "completion evidence ownership opening balance");
        orders.place(ISSUER, SUBJECT, "processing-completion-read-key", collection(1));
        UUID orderId = jdbc.queryForObject("SELECT id FROM orders.order_header", UUID.class);
        processing.start(orderId, ISSUER, "fulfillment-operator-read");
        processing.complete(orderId, ISSUER, "fulfillment-operator-read", "proof://collection/456");

        var evidence = processing.getCompletion(orderId, ISSUER, SUBJECT, true);
        assertEquals("CUSTOMER_COLLECTION", evidence.fulfillmentMethod());
        assertEquals("proof://collection/456", evidence.proofReference());
        assertNotNull(evidence.completedAt());

        UUID anotherCustomer = UUID.fromString("10000000-0000-0000-0000-000000000099");
        when(identities.findCustomerId(ISSUER, "another-customer")).thenReturn(Optional.of(anotherCustomer));
        assertThrows(com.easadv.enterpriseorderplatform.orders.application.contract.OrderCompletionOwnershipException.class,
                () -> processing.getCompletion(orderId, ISSUER, "another-customer", true));
    }

    @Test
    void directDeliveryCompletionUsesImmutableOrderFulfillmentMethodAndAddressSnapshot() {
        inventory.openBalance(PRODUCT_ID, 5, "direct delivery completion opening balance");
        PlaceOrderCommand delivery = new PlaceOrderCommand(FulfillmentMethod.DIRECT_DELIVERY,
                List.of(new OrderLineCommand(PRODUCT_ID, 1L)),
                new OrderDeliveryAddressCommand("01001000", "Praça da Sé", "100", "Sé",
                        "São Paulo", "SP", "BR", "Bloco A", "Recipient"));
        orders.place(ISSUER, SUBJECT, "direct-delivery-completion-key", delivery);
        UUID orderId = jdbc.queryForObject("SELECT id FROM orders.order_header", UUID.class);
        processing.start(orderId, ISSUER, "fulfillment-operator-delivery");
        processing.complete(orderId, ISSUER, "fulfillment-operator-delivery", "proof://delivery/789");

        assertEquals("DIRECT_DELIVERY", jdbc.queryForObject(
                "SELECT fulfillment_method FROM processing.fulfillment_completion WHERE order_id = ?",
                String.class, orderId));
        assertEquals("Praça da Sé", jdbc.queryForObject(
                "SELECT delivery_street FROM orders.order_header WHERE id = ?", String.class, orderId));
        assertEquals("01001000", jdbc.queryForObject(
                "SELECT delivery_postal_code FROM orders.order_header WHERE id = ?", String.class, orderId));
        assertEquals("COMPLETED", jdbc.queryForObject(
                "SELECT status FROM orders.order_header WHERE id = ?", String.class, orderId));
    }

    @Test
    void completionAuditFailureRollsBackOrderStockAndCompletionRecord() {
        inventory.openBalance(PRODUCT_ID, 5, "completion rollback opening balance");
        orders.place(ISSUER, SUBJECT, "processing-complete-audit-failure-key", collection(2));
        UUID orderId = jdbc.queryForObject("SELECT id FROM orders.order_header", UUID.class);
        processing.start(orderId, ISSUER, "fulfillment-operator-rollback");
        doAnswer(invocation -> {
            AuditEvent event = invocation.getArgument(0);
            if ("ORDER_COMPLETED".equals(event.action())) {
                throw new IllegalStateException("simulated completion audit outage");
            }
            return null;
        }).when(audit).record(any(AuditEvent.class));

        assertThrows(IllegalStateException.class,
                () -> processing.complete(orderId, ISSUER, "fulfillment-operator-rollback", null));

        assertEquals("PROCESSING", jdbc.queryForObject(
                "SELECT status FROM orders.order_header WHERE id = ?", String.class, orderId));
        assertEquals("RESERVED", jdbc.queryForObject(
                "SELECT status FROM inventory.stock_reservation WHERE order_id = ?", String.class, orderId));
        assertEquals(2L, jdbc.queryForObject(
                "SELECT reserved FROM inventory.stock_balance WHERE product_id = ?", Long.class, PRODUCT_ID));
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM processing.fulfillment_completion WHERE order_id = ?", Integer.class, orderId));
    }

    @Test
    void inventoryConsumptionAuditFailureRollsBackOrderAndCompletionTogether() {
        inventory.openBalance(PRODUCT_ID, 5, "inventory consume audit rollback opening balance");
        orders.place(ISSUER, SUBJECT, "processing-consume-audit-failure-key", collection(2));
        UUID orderId = jdbc.queryForObject("SELECT id FROM orders.order_header", UUID.class);
        processing.start(orderId, ISSUER, "fulfillment-operator-inventory-audit");
        doAnswer(invocation -> {
            AuditEvent event = invocation.getArgument(0);
            if ("STOCK_RESERVATION_CONSUMED".equals(event.action())) {
                throw new IllegalStateException("simulated inventory consumption audit outage");
            }
            return null;
        }).when(audit).record(any(AuditEvent.class));

        assertThrows(IllegalStateException.class,
                () -> processing.complete(orderId, ISSUER, "fulfillment-operator-inventory-audit", null));

        assertEquals("PROCESSING", jdbc.queryForObject(
                "SELECT status FROM orders.order_header WHERE id = ?", String.class, orderId));
        assertEquals("RESERVED", jdbc.queryForObject(
                "SELECT status FROM inventory.stock_reservation WHERE order_id = ?", String.class, orderId));
        assertEquals(2L, jdbc.queryForObject(
                "SELECT reserved FROM inventory.stock_balance WHERE product_id = ?", Long.class, PRODUCT_ID));
        assertEquals(5L, jdbc.queryForObject(
                "SELECT on_hand FROM inventory.stock_balance WHERE product_id = ?", Long.class, PRODUCT_ID));
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM processing.fulfillment_completion WHERE order_id = ?", Integer.class, orderId));
    }

    @Test
    void completionRejectsProofReferenceLongerThan512CharactersWithoutSideEffects() {
        inventory.openBalance(PRODUCT_ID, 5, "completion proof validation opening balance");
        orders.place(ISSUER, SUBJECT, "processing-proof-length-key", collection(1));
        UUID orderId = jdbc.queryForObject("SELECT id FROM orders.order_header", UUID.class);
        processing.start(orderId, ISSUER, "fulfillment-operator-proof-validation");

        assertThrows(IllegalArgumentException.class, () ->
                processing.complete(orderId, ISSUER, "fulfillment-operator-proof-validation", "x".repeat(513)));

        assertEquals("PROCESSING", jdbc.queryForObject(
                "SELECT status FROM orders.order_header WHERE id = ?", String.class, orderId));
        assertEquals("RESERVED", jdbc.queryForObject(
                "SELECT status FROM inventory.stock_reservation WHERE order_id = ?", String.class, orderId));
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM processing.fulfillment_completion WHERE order_id = ?", Integer.class, orderId));
    }

    @Test
    void competingCompletionRequestsAllowExactlyOneTransition() throws Exception {
        inventory.openBalance(PRODUCT_ID, 5, "completion concurrency opening balance");
        orders.place(ISSUER, SUBJECT, "processing-complete-race-key", collection(1));
        UUID orderId = jdbc.queryForObject("SELECT id FROM orders.order_header", UUID.class);
        processing.start(orderId, ISSUER, "fulfillment-operator-race");
        java.util.concurrent.CountDownLatch ready = new java.util.concurrent.CountDownLatch(2);
        java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.Callable<Boolean> attempt = () -> {
                ready.countDown();
                if (!start.await(10, java.util.concurrent.TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out waiting to start competing completion requests");
                }
                try {
                    Jwt workerJwt = Jwt.withTokenValue("completion-race-token")
                            .header("alg", "none").issuer(ISSUER)
                            .subject(Thread.currentThread().getName()).build();
                    SecurityContextHolder.getContext().setAuthentication(
                            new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(
                                    workerJwt, List.of(new SimpleGrantedAuthority("ROLE_FULFILLMENT_OPERATOR"))));
                    processing.complete(orderId, ISSUER, Thread.currentThread().getName(), null);
                    return true;
                } catch (com.easadv.enterpriseorderplatform.orders.application.contract.OrderProcessingCompleteException conflict) {
                    return false;
                } finally {
                    SecurityContextHolder.clearContext();
                }
            };
            var first = executor.submit(attempt);
            var second = executor.submit(attempt);
            assertTrue(ready.await(10, java.util.concurrent.TimeUnit.SECONDS));
            start.countDown();
            assertNotEquals(first.get(20, java.util.concurrent.TimeUnit.SECONDS),
                    second.get(20, java.util.concurrent.TimeUnit.SECONDS));
            assertEquals("COMPLETED", jdbc.queryForObject(
                    "SELECT status FROM orders.order_header WHERE id = ?", String.class, orderId));
            assertEquals(1, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM processing.fulfillment_completion WHERE order_id = ?",
                    Integer.class, orderId));
            assertEquals(0L, jdbc.queryForObject(
                    "SELECT reserved FROM inventory.stock_balance WHERE product_id = ?", Long.class, PRODUCT_ID));
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void fulfillmentCompletionRecordsCannotBeUpdatedOrDeleted() {
        inventory.openBalance(PRODUCT_ID, 5, "completion immutability opening balance");
        orders.place(ISSUER, SUBJECT, "processing-complete-immutable-key", collection(1));
        UUID orderId = jdbc.queryForObject("SELECT id FROM orders.order_header", UUID.class);
        processing.start(orderId, ISSUER, "fulfillment-operator-immutable");
        processing.complete(orderId, ISSUER, "fulfillment-operator-immutable", null);

        assertThrows(org.springframework.dao.DataAccessException.class, () ->
                jdbc.update("UPDATE processing.fulfillment_completion SET proof_reference = 'changed' WHERE order_id = ?",
                        orderId));
        assertThrows(org.springframework.dao.DataAccessException.class, () ->
                jdbc.update("DELETE FROM processing.fulfillment_completion WHERE order_id = ?", orderId));
    }

    private PlaceOrderCommand collection(long quantity) {
        return new PlaceOrderCommand(FulfillmentMethod.CUSTOMER_COLLECTION,
                List.of(new OrderLineCommand(PRODUCT_ID, quantity)), null);
    }
}
