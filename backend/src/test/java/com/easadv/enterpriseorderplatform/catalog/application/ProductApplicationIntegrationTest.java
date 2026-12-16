package com.easadv.enterpriseorderplatform.catalog.application;

import com.easadv.enterpriseorderplatform.catalog.domain.ProductStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class ProductApplicationIntegrationTest {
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

    @Autowired ProductApplicationService service;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mockMvc;

    private ProductActor admin() {
        return new ProductActor(ISSUER, "catalog-admin");
    }

    @Test
    void createsProductWithNormalizedSkuAndSameTransactionAuditFact() {
        var product = service.create(" valve-001 ", "Industrial Valve",
                new BigDecimal("125.90"), admin());

        assertEquals("VALVE-001", product.sku());
        assertEquals(ProductStatus.ACTIVE, product.status());
        assertEquals("BRL", product.currency());
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit.audit_record WHERE aggregate_id=? AND action='PRODUCT_CREATED'",
                Integer.class, product.id()));
        assertEquals("125.90", jdbc.queryForObject(
                "SELECT price::text FROM catalog.product WHERE id=?",
                String.class, product.id()));
    }

    @Test
    void normalizedSkuIsUniqueEvenWhenExistingProductIsInactive() {
        var product = service.create("sku-duplicate", "First product", new BigDecimal("10.00"), admin());
        service.changeStatus(product.id(), ProductStatus.INACTIVE, admin());

        assertThrows(DataIntegrityViolationException.class,
                () -> service.create(" SKU-DUPLICATE ", "Second product",
                        new BigDecimal("20.00"), admin()));
    }

    @Test
    void productCommercialUpdateIsPersistedAndAudited() {
        var product = service.create("sku-before-update", "Before update",
                new BigDecimal("10.00"), admin());

        var updated = service.update(product.id(), " sku-after-update ", "After update",
                new BigDecimal("25.50"), admin());

        assertEquals("SKU-AFTER-UPDATE", updated.sku());
        assertEquals("After update", updated.description());
        assertEquals(new BigDecimal("25.50"), updated.price());
        assertEquals(2, jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit.audit_record WHERE aggregate_id=?",
                Integer.class, product.id()));
    }

    @Test
    void inactiveProductIsNotEligibleForNewOrders() {
        var product = service.create("sku-inactive", "Inactive product", new BigDecimal("5.00"), admin());
        service.changeStatus(product.id(), ProductStatus.INACTIVE, admin());

        assertThrows(ProductNotEligibleException.class,
                () -> service.getOrderEligibleProduct(product.id()));
    }

    @Test
    void activeProductContractReturnsCurrentCommercialSnapshot() {
        var product = service.create("sku-snapshot", "Snapshot description",
                new BigDecimal("15.75"), admin());

        ProductSnapshot snapshot = service.getOrderEligibleProduct(product.id());

        assertEquals(product.id(), snapshot.productId());
        assertEquals("SKU-SNAPSHOT", snapshot.sku());
        assertEquals("Snapshot description", snapshot.description());
        assertEquals(new BigDecimal("15.75"), snapshot.unitPrice());
        assertEquals("BRL", snapshot.currency());
    }

    @Test
    void statusChangeIsAuditedAndIdempotentForSameStatus() {
        var product = service.create("sku-status", "Status product", new BigDecimal("5.00"), admin());
        service.changeStatus(product.id(), ProductStatus.INACTIVE, admin());
        service.changeStatus(product.id(), ProductStatus.INACTIVE, admin());

        assertEquals(2, jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit.audit_record WHERE aggregate_id=?",
                Integer.class, product.id()));
    }

    @Test
    void activeProductListingUsesPaginationAndSortAllowlist() {
        service.create("sku-page-b", "Page B", new BigDecimal("2.00"), admin());
        service.create("sku-page-a", "Page A", new BigDecimal("1.00"), admin());

        ProductPage firstPage = service.list(ProductStatus.ACTIVE,
                new ProductPageRequest(0, 1, "sku", "ASC"));
        ProductPage secondPage = service.list(ProductStatus.ACTIVE,
                new ProductPageRequest(1, 1, "sku", "ASC"));

        assertEquals(1, firstPage.content().size());
        assertEquals(1, firstPage.size());
        assertTrue(firstPage.totalElements() >= 2);
        assertEquals(1, secondPage.content().size());
        assertTrue(firstPage.content().getFirst().sku()
                .compareTo(secondPage.content().getFirst().sku()) < 0);
    }

    @Test
    void auditFailureRollsBackProductCreation() {
        jdbc.execute("""
                CREATE OR REPLACE FUNCTION audit.reject_catalog_created() RETURNS trigger
                LANGUAGE plpgsql AS $func$
                BEGIN
                    IF NEW.action = 'PRODUCT_CREATED' THEN
                        RAISE EXCEPTION 'simulated catalog audit failure';
                    END IF;
                    RETURN NEW;
                END;
                $func$
                """);
        jdbc.execute("""
                CREATE TRIGGER trg_test_reject_catalog_created
                BEFORE INSERT ON audit.audit_record
                FOR EACH ROW EXECUTE FUNCTION audit.reject_catalog_created()
                """);
        try {
            assertThrows(RuntimeException.class,
                    () -> service.create("sku-audit-rollback", "Must roll back",
                            new BigDecimal("12.00"), admin()));
            assertEquals(0, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM catalog.product WHERE sku='SKU-AUDIT-ROLLBACK'",
                    Integer.class));
        } finally {
            jdbc.execute("DROP TRIGGER IF EXISTS trg_test_reject_catalog_created ON audit.audit_record");
            jdbc.execute("DROP FUNCTION IF EXISTS audit.reject_catalog_created()");
        }
    }


    @Test
    void auditFailureRollsBackProductUpdateAndStatusChange() {
        var product = service.create("sku-audit-update", "Original description",
                new BigDecimal("10.00"), admin());
        jdbc.execute("""
                CREATE OR REPLACE FUNCTION audit.reject_catalog_changes() RETURNS trigger
                LANGUAGE plpgsql AS $func$
                BEGIN
                    RAISE EXCEPTION 'simulated catalog audit failure';
                END;
                $func$
                """);
        jdbc.execute("""
                CREATE TRIGGER trg_test_reject_catalog_changes
                BEFORE INSERT ON audit.audit_record
                FOR EACH ROW EXECUTE FUNCTION audit.reject_catalog_changes()
                """);
        try {
            assertThrows(RuntimeException.class,
                    () -> service.update(product.id(), "sku-audit-updated", "Changed description",
                            new BigDecimal("22.00"), admin()));
            var unchanged = service.getById(product.id());
            assertEquals("SKU-AUDIT-UPDATE", unchanged.sku());
            assertEquals("Original description", unchanged.description());
            assertEquals(new BigDecimal("10.00"), unchanged.price());

            assertThrows(RuntimeException.class,
                    () -> service.changeStatus(product.id(), ProductStatus.INACTIVE, admin()));
            assertEquals(ProductStatus.ACTIVE, service.getById(product.id()).status());
            assertEquals(1, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM audit.audit_record WHERE aggregate_id=?",
                    Integer.class, product.id()));
        } finally {
            jdbc.execute("DROP TRIGGER IF EXISTS trg_test_reject_catalog_changes ON audit.audit_record");
            jdbc.execute("DROP FUNCTION IF EXISTS audit.reject_catalog_changes()");
        }
    }

    @Test
    void administratorCanCreateProductAndPriceIsSerializedAsDecimalString() throws Exception {
        String body = """
                {"sku":"api-sku-001","description":"API product","price":"99.90"}
                """;

        mockMvc.perform(post("/api/products")
                        .with(jwt().jwt(token -> token.claim("iss", ISSUER).subject("admin-api"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRATOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sku").value("API-SKU-001"))
                .andExpect(jsonPath("$.price").value("99.90"))
                .andExpect(jsonPath("$.currency").value("BRL"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void customerRoleCannotCreateProduct() throws Exception {
        String body = """
                {"sku":"blocked-sku","description":"Blocked product","price":"1.00"}
                """;

        mockMvc.perform(post("/api/products")
                        .with(jwt().jwt(token -> token.claim("iss", ISSUER).subject("customer-api"))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());
    }

    @Test
    void customerCannotReadInactiveProduct() throws Exception {
        var product = service.create("private-inactive", "Private inactive", BigDecimal.ONE, admin());
        service.changeStatus(product.id(), ProductStatus.INACTIVE, admin());

        mockMvc.perform(get("/api/products/{id}", product.id())
                        .with(jwt().jwt(token -> token.claim("iss", ISSUER).subject("customer-api"))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("product-not-found"));
    }

    @Test
    void administratorCanDeactivateAndReactivateProductThroughApi() throws Exception {
        var product = service.create("api-status-sku", "API status product",
                new BigDecimal("8.00"), admin());

        mockMvc.perform(patch("/api/products/{id}/status", product.id())
                        .with(jwt().jwt(token -> token.claim("iss", ISSUER).subject("admin-api"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRATOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));

        mockMvc.perform(patch("/api/products/{id}/status", product.id())
                        .with(jwt().jwt(token -> token.claim("iss", ISSUER).subject("admin-api"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRATOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void rejectsExcessivePriceScaleAtHttpBoundary() throws Exception {
        String body = """
                {"sku":"precision-sku","description":"Precision product","price":"1.234"}
                """;

        mockMvc.perform(post("/api/products")
                        .with(jwt().jwt(token -> token.claim("iss", ISSUER).subject("admin-api"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRATOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid-product-request"));
    }
}
