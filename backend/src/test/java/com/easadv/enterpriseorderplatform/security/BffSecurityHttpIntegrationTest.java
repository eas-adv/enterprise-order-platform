package com.easadv.enterpriseorderplatform.security;

import io.swagger.v3.oas.annotations.Hidden;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {
                "app.bff.enabled=true",
                "app.bff.token-encryption-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
                "app.bff.token-encryption-key-id=bff-security-test-key",
                "app.bff.cookie.secure=false"
        }
)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
@Import(BffSecurityHttpIntegrationTest.TestControllerConfiguration.class)
class BffSecurityHttpIntegrationTest {

    private static final String ALLOWED_ORIGIN = "http://localhost:4200";

    @Container
    private static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer("postgres:19.0-alpine3.25")
                    .withDatabaseName("enterprise_order_platform")
                    .withUsername("eop_test")
                    .withPassword("eop_test_password");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private MockMvc mockMvc;

    @Test
    void bffMustRejectRequestsUntilCookieAuthenticationIsImplemented() throws Exception {
        mockMvc.perform(get("/bff/session"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void bffMustNotAcceptTheExistingBearerAuthentication() throws Exception {
        mockMvc.perform(get("/bff/session")
                        .header("Authorization", "Bearer test-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void bffMustRejectStateChangingRequestsWithoutAnAllowedOrigin() throws Exception {
        mockMvc.perform(post("/bff/session/accounts/select").with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    void bffMustRejectStateChangingRequestsWithoutCsrfToken() throws Exception {
        mockMvc.perform(post("/bff/session/accounts/select")
                        .header("Origin", ALLOWED_ORIGIN))
                .andExpect(status().isForbidden());
    }

    @Test
    void validOriginAndCsrfTokenPassCsrfFilterButStillRequireBffAuthentication() throws Exception {
        mockMvc.perform(post("/bff/session/accounts/select")
                        .header("Origin", ALLOWED_ORIGIN)
                        .with(csrf()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void existingBearerApiChainMustRemainOperational() throws Exception {
        mockMvc.perform(get("/api/security-test/bff-isolation").with(jwt()))
                .andExpect(status().isOk());
    }

    @Test
    void bffCorsMustAllowOnlyTheConfiguredCredentialedOrigin() throws Exception {
        mockMvc.perform(options("/bff/session")
                        .header("Origin", ALLOWED_ORIGIN)
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "X-XSRF-TOKEN,Content-Type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", ALLOWED_ORIGIN))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
    }

    @Test
    void bffCorsMustRejectUnconfiguredOrigins() throws Exception {
        mockMvc.perform(options("/bff/session")
                        .header("Origin", "https://untrusted.example")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "X-XSRF-TOKEN"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestControllerConfiguration {

        @Bean
        BffSecurityTestController bffSecurityTestController() {
            return new BffSecurityTestController();
        }
    }

    @Hidden
    @RestController
    static class BffSecurityTestController {

        @GetMapping("/api/security-test/bff-isolation")
        String bearerApi() {
            return "bearer-api";
        }
    }
}
