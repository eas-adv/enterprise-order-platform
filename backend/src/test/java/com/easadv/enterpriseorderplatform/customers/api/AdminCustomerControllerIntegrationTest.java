package com.easadv.enterpriseorderplatform.customers.api;

import com.easadv.enterpriseorderplatform.customers.application.CustomerStore;
import com.easadv.enterpriseorderplatform.customers.domain.Customer;
import com.easadv.enterpriseorderplatform.customers.domain.CustomerStatus;
import com.easadv.enterpriseorderplatform.customers.domain.CustomerType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class AdminCustomerControllerIntegrationTest {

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

    @Autowired
    MockMvc mockMvc;

    @Autowired
    CustomerStore customerStore;

    @Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}")
    String configuredIssuer;

    @Test
    void queueFiltersPaginatesAndOmitsTaxIdentifierWhileDetailIncludesIt() throws Exception {
        Customer first = saveCustomer("Queue Alpha", CustomerStatus.PENDING_APPROVAL);
        Customer second = saveCustomer("Queue Beta", CustomerStatus.PENDING_APPROVAL);
        Customer active = saveCustomer("Queue Active", CustomerStatus.ACTIVE);
        saveCustomer("Queue Rejected", CustomerStatus.REJECTED);

        var administrator = administrator();

        mockMvc.perform(get("/api/admin/customers")
                        .param("page", "0")
                        .param("size", "1")
                        .param("sortBy", "commercialName")
                        .param("direction", "ASC")
                        .with(administrator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content[0].id").value(first.id().toString()))
                .andExpect(jsonPath("$.content[0].commercialName").value("Queue Alpha"))
                .andExpect(jsonPath("$.content[0].taxIdentifier").doesNotExist());

        mockMvc.perform(get("/api/admin/customers")
                        .param("page", "1")
                        .param("size", "1")
                        .param("sortBy", "commercialName")
                        .param("direction", "ASC")
                        .with(administrator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(second.id().toString()));

        mockMvc.perform(get("/api/admin/customers")
                        .param("status", "ALL")
                        .param("size", "100")
                        .with(administrator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4));

        mockMvc.perform(get("/api/admin/customers")
                        .param("status", "ALL")
                        .param("size", "101")
                        .with(administrator))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/admin/customers")
                        .param("sortBy", "taxIdentifier")
                        .with(administrator))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/admin/customers")
                        .param("status", "UNKNOWN")
                        .with(administrator))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/admin/customers/{customerId}", active.id())
                        .with(administrator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(active.id().toString()))
                .andExpect(jsonPath("$.taxIdentifier").value(active.taxIdentifier()));

        mockMvc.perform(get("/api/admin/customers/{customerId}", UUID.randomUUID())
                        .with(administrator))
                .andExpect(status().isNotFound());
    }

    @Test
    void queueAndDetailRequireAdministratorRoleAndAuthentication() throws Exception {
        mockMvc.perform(get("/api/admin/customers"))
                .andExpect(status().isUnauthorized());

        var customer = jwt().jwt(token -> token
                        .issuer(configuredIssuer)
                        .subject("customer-review-denial"))
                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"));

        mockMvc.perform(get("/api/admin/customers").with(customer))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/customers/{customerId}", UUID.randomUUID()).with(customer))
                .andExpect(status().isForbidden());
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor administrator() {
        return jwt().jwt(token -> token
                        .issuer(configuredIssuer)
                        .subject("admin-customer-review"))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRATOR"));
    }

    private Customer saveCustomer(String name, CustomerStatus status) {
        String cpf = validCpf(String.format("%09d", Math.floorMod(name.hashCode(), 1_000_000_000)));
        Instant now = Instant.now();
        Customer customer = new Customer(
                UUID.randomUUID(),
                CustomerType.INDIVIDUAL,
                name,
                null,
                null,
                cpf,
                name.toLowerCase().replace(' ', '.') + "@example.com",
                "+5511999999999",
                status,
                now,
                now);
        return customerStore.save(customer);
    }

    private String validCpf(String base) {
        int firstSum = 0;
        for (int i = 0; i < 9; i++) {
            firstSum += Character.digit(base.charAt(i), 10) * (10 - i);
        }
        int firstDigit = firstSum % 11 < 2 ? 0 : 11 - firstSum % 11;
        int secondSum = 0;
        for (int i = 0; i < 9; i++) {
            secondSum += Character.digit(base.charAt(i), 10) * (11 - i);
        }
        secondSum += firstDigit * 2;
        int secondDigit = secondSum % 11 < 2 ? 0 : 11 - secondSum % 11;
        return base + firstDigit + secondDigit;
    }
}
