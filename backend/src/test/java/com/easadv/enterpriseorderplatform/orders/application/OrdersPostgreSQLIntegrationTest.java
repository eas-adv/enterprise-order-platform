package com.easadv.enterpriseorderplatform.orders.application;

import com.easadv.enterpriseorderplatform.audit.application.AuditEvent;
import com.easadv.enterpriseorderplatform.audit.application.AuditRecorder;
import com.easadv.enterpriseorderplatform.catalog.application.contract.OrderProductSnapshot;
import com.easadv.enterpriseorderplatform.catalog.application.contract.ProductOrderDirectory;
import com.easadv.enterpriseorderplatform.customers.application.contract.CustomerOrderDirectory;
import com.easadv.enterpriseorderplatform.customers.application.contract.OrderCustomerSnapshot;
import com.easadv.enterpriseorderplatform.identity.application.contract.CustomerIdentityLookup;
import com.easadv.enterpriseorderplatform.inventory.application.contract.OrderInventoryConflictException;
import com.easadv.enterpriseorderplatform.inventory.application.contract.OrderInventoryReservation;
import com.easadv.enterpriseorderplatform.orders.domain.FulfillmentMethod;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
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
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class OrdersPostgreSQLIntegrationTest {
    private static final String ISSUER = "https://issuer.example/realm";
    private static final String SUBJECT = "order-customer-subject";
    private static final UUID CUSTOMER_ID = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID PRODUCT_ID = UUID.fromString("20000000-0000-0000-0000-000000000001");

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
    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean CustomerIdentityLookup identities;
    @MockitoBean CustomerOrderDirectory customers;
    @MockitoBean ProductOrderDirectory products;
    @MockitoBean OrderInventoryReservation inventory;
    @MockitoBean AuditRecorder audit;

    @BeforeEach
    void resetDatabaseAndContracts() {
        jdbc.execute("TRUNCATE TABLE processing.fulfillment_completion, orders.order_line, orders.order_header, orders.idempotency_record");
        when(identities.findCustomerId(ISSUER, SUBJECT)).thenReturn(Optional.of(CUSTOMER_ID));
        when(customers.getOrderEligibleCustomer(CUSTOMER_ID)).thenReturn(
                new OrderCustomerSnapshot(CUSTOMER_ID, "Customer Integration", "12345678901"));
        when(products.getOrderEligibleProduct(PRODUCT_ID)).thenReturn(
                new OrderProductSnapshot(PRODUCT_ID, "SKU-POSTGRES", "PostgreSQL Product",
                        new BigDecimal("12.50"), "BRL"));
        when(inventory.reserveForOrder(any(UUID.class), anyList())).thenReturn(UUID.randomUUID());
    }

    @Test
    void persistsOrderLinesAndIdempotencyReplayOnPostgreSQL19() {
        PlaceOrderCommand command = collection(2L);
        String first = orders.place(ISSUER, SUBJECT, "pg-order-key", command);
        String replay = orders.place(ISSUER, SUBJECT, "pg-order-key", command);

        assertEquals(first, replay);
        assertEquals(1, count("orders.order_header"));
        assertEquals(1, count("orders.order_line"));
        assertEquals(1, count("orders.idempotency_record"));
        assertEquals("25.00", jdbc.queryForObject(
                "SELECT total::text FROM orders.order_header", String.class));
        verify(inventory, times(1)).reserveForOrder(any(UUID.class), anyList());
        verify(audit, times(1)).record(any(AuditEvent.class));
    }

    @Test
    void sameKeyWithDifferentPayloadReturnsConflictWithoutSecondOrder() {
        orders.place(ISSUER, SUBJECT, "pg-conflict-key", collection(1L));

        assertThrows(OrderIdempotencyConflictException.class,
                () -> orders.place(ISSUER, SUBJECT, "pg-conflict-key", collection(2L)));

        assertEquals(1, count("orders.order_header"));
        assertEquals(1, count("orders.idempotency_record"));
        verify(inventory, times(1)).reserveForOrder(any(UUID.class), anyList());
    }

    @Test
    void inventoryFailureRollsBackOrderAndIdempotencyClaim() {
        when(inventory.reserveForOrder(any(UUID.class), anyList()))
                .thenThrow(new OrderInventoryConflictException());

        assertThrows(OrderInventoryConflictException.class,
                () -> orders.place(ISSUER, SUBJECT, "pg-rollback-stock", collection(1L)));

        assertEquals(0, count("orders.order_header"));
        assertEquals(0, count("orders.order_line"));
        assertEquals(0, count("orders.idempotency_record"));
        verify(audit, never()).record(any());
    }

    @Test
    void auditFailureRollsBackOrderLinesAndIdempotencyClaim() {
        doThrow(new IllegalStateException("simulated audit outage"))
                .when(audit).record(any(AuditEvent.class));

        assertThrows(IllegalStateException.class,
                () -> orders.place(ISSUER, SUBJECT, "pg-rollback-audit", collection(1L)));

        assertEquals(0, count("orders.order_header"));
        assertEquals(0, count("orders.order_line"));
        assertEquals(0, count("orders.idempotency_record"));
    }

    @Test
    void customerCanReadOnlyTheirOwnOrder() {
        String body = orders.place(ISSUER, SUBJECT, "pg-owner-key", collection(1L));
        UUID orderId = jdbc.queryForObject("SELECT id FROM orders.order_header", UUID.class);
        assertEquals(CUSTOMER_ID, orders.get(ISSUER, SUBJECT, true, orderId).customerId());

        UUID otherCustomer = UUID.randomUUID();
        when(identities.findCustomerId(ISSUER, "other-subject")).thenReturn(Optional.of(otherCustomer));
        assertThrows(OrderNotFoundException.class,
                () -> orders.get(ISSUER, "other-subject", true, orderId));
    }


    @Test
    void placeOrderHttpReturns201AndJsonRepresentation() throws Exception {
        mockMvc.perform(post("/api/orders")
                        .header("Idempotency-Key", "http-success-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fulfillmentMethod":"CUSTOMER_COLLECTION","lines":[
                                {"productId":"20000000-0000-0000-0000-000000000001","quantity":1}]}
                                """)
                        .with(jwt().jwt(token -> token.issuer(ISSUER).subject(SUBJECT))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.total").value("12.50"))
                .andExpect(jsonPath("$.currency").value("BRL"));
        assertEquals(1, count("orders.order_header"));
        assertEquals(1, count("orders.idempotency_record"));
    }

    @Test
    void missingIdempotencyKeyReturns400ProblemDetail() throws Exception {
        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fulfillmentMethod":"CUSTOMER_COLLECTION","lines":[
                                {"productId":"20000000-0000-0000-0000-000000000001","quantity":1}]}
                                """)
                        .with(jwt().jwt(token -> token.issuer(ISSUER).subject(SUBJECT))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("invalid-order-request"));
        assertEquals(0, count("orders.order_header"));
        assertEquals(0, count("orders.idempotency_record"));
    }

    @Test
    void sameKeyDifferentPayloadReturns409ProblemDetailOverHttp() throws Exception {
        String requestOne = """
                {"fulfillmentMethod":"CUSTOMER_COLLECTION","lines":[
                {"productId":"20000000-0000-0000-0000-000000000001","quantity":1}]}
                """;
        String requestTwo = """
                {"fulfillmentMethod":"CUSTOMER_COLLECTION","lines":[
                {"productId":"20000000-0000-0000-0000-000000000001","quantity":2}]}
                """;
        var customer = jwt().jwt(token -> token.issuer(ISSUER).subject(SUBJECT))
                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"));

        mockMvc.perform(post("/api/orders").header("Idempotency-Key", "http-conflict-key")
                        .contentType(MediaType.APPLICATION_JSON).content(requestOne).with(customer))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/orders").header("Idempotency-Key", "http-conflict-key")
                        .contentType(MediaType.APPLICATION_JSON).content(requestTwo).with(customer))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.code").value("idempotency-conflict"));

        assertEquals(1, count("orders.order_header"));
        assertEquals(1, count("orders.idempotency_record"));
        verify(inventory, times(1)).reserveForOrder(any(UUID.class), anyList());
    }

    @Test
    void inventoryConflictReturns409ProblemDetailOverHttp() throws Exception {
        when(inventory.reserveForOrder(any(UUID.class), anyList()))
                .thenThrow(new OrderInventoryConflictException());

        mockMvc.perform(post("/api/orders").header("Idempotency-Key", "http-stock-conflict")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fulfillmentMethod":"CUSTOMER_COLLECTION","lines":[
                                {"productId":"20000000-0000-0000-0000-000000000001","quantity":1}]}
                                """)
                        .with(jwt().jwt(token -> token.issuer(ISSUER).subject(SUBJECT))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.code").value("inventory-conflict"));

        assertEquals(0, count("orders.order_header"));
        assertEquals(0, count("orders.idempotency_record"));
    }

    @Test
    void customerCannotReadAnotherCustomersOrderOverHttp() throws Exception {
        orders.place(ISSUER, SUBJECT, "http-owner-key", collection(1L));
        UUID orderId = jdbc.queryForObject("SELECT id FROM orders.order_header", UUID.class);
        when(identities.findCustomerId(ISSUER, "other-http-subject"))
                .thenReturn(Optional.of(UUID.randomUUID()));

        mockMvc.perform(get("/api/orders/{orderId}", orderId)
                        .with(jwt().jwt(token -> token.issuer(ISSUER).subject("other-http-subject"))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("order-not-found"));
    }

    @Test
    void simultaneousSameKeyRequestsCreateOnlyOneOrderAndReservation() throws Exception {
        CountDownLatch firstReservationEntered = new CountDownLatch(1);
        CountDownLatch releaseFirstReservation = new CountDownLatch(1);
        CountDownLatch secondRequestStarted = new CountDownLatch(1);
        AtomicInteger reservations = new AtomicInteger();
        doAnswer(invocation -> {
            if (reservations.incrementAndGet() == 1) {
                firstReservationEntered.countDown();
                if (!releaseFirstReservation.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out waiting to release first transaction");
                }
            }
            return UUID.randomUUID();
        }).when(inventory).reserveForOrder(any(UUID.class), anyList());

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<String> first = executor.submit(() ->
                    orders.place(ISSUER, SUBJECT, "pg-concurrent-key", collection(1L)));
            assertTrue(firstReservationEntered.await(10, TimeUnit.SECONDS));

            Future<String> second = executor.submit(() -> {
                secondRequestStarted.countDown();
                return orders.place(ISSUER, SUBJECT, "pg-concurrent-key", collection(1L));
            });
            assertTrue(secondRequestStarted.await(10, TimeUnit.SECONDS));
            awaitConcurrentIdempotencyInsertLock();
            releaseFirstReservation.countDown();

            String firstBody = first.get(20, TimeUnit.SECONDS);
            String secondBody = second.get(20, TimeUnit.SECONDS);
            assertEquals(firstBody, secondBody);
            assertEquals(1, count("orders.order_header"));
            assertEquals(1, count("orders.idempotency_record"));
            assertEquals(1, reservations.get());
        } finally {
            releaseFirstReservation.countDown();
            executor.shutdownNow();
        }
    }


    private void awaitConcurrentIdempotencyInsertLock() throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            Integer waiting = jdbc.queryForObject("""
                    SELECT COUNT(*)
                    FROM pg_stat_activity
                    WHERE datname = current_database()
                      AND pid <> pg_backend_pid()
                      AND wait_event_type = 'Lock'
                      AND query ILIKE 'insert into orders.idempotency_record%'
                    """, Integer.class);
            if (waiting != null && waiting > 0) return;
            Thread.sleep(25);
        }
        fail("Second request never waited on the PostgreSQL idempotency unique-key insert");
    }

    private PlaceOrderCommand collection(long quantity) {
        return new PlaceOrderCommand(FulfillmentMethod.CUSTOMER_COLLECTION,
                List.of(new OrderLineCommand(PRODUCT_ID, quantity)), null);
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }
}
