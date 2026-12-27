package com.easadv.enterpriseorderplatform.security;

import com.easadv.enterpriseorderplatform.sessions.application.BrowserSessionApplicationService;
import com.easadv.enterpriseorderplatform.sessions.application.contract.AccountSessionCredentials;
import com.easadv.enterpriseorderplatform.sessions.application.contract.CreatedBrowserSession;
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
import org.springframework.security.core.Authentication;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfToken;
import jakarta.servlet.http.Cookie;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {
                "app.bff.enabled=true",
                "app.bff.token-encryption-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
                "app.bff.token-encryption-key-id=bff-security-test-key",
                "app.bff.cookie.secure=false",
                "app.bff.cookie.name=EOP_BFF_SESSION_TEST"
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

    @Autowired
    private FilterChainProxy filterChainProxy;

    @Autowired
    private BrowserSessionApplicationService browserSessions;

    @Autowired
    private BffSessionCookieCodec sessionCookieCodec;

    @Test
    void bffMustRejectRequestsWithoutAnOpaqueSessionCookie() throws Exception {
        mockMvc.perform(get("/bff/session"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void malformedOpaqueCookieMustNotAuthenticate() throws Exception {
        mockMvc.perform(get("/bff/security-test/authenticated")
                        .cookie(new Cookie("EOP_BFF_SESSION_TEST", "not-a-valid-cookie")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unknownOpaqueCookieMustNotAuthenticate() throws Exception {
        String unknown = Base64.getUrlEncoder().withoutPadding().encodeToString(
                new byte[32]);
        mockMvc.perform(get("/bff/security-test/authenticated")
                        .cookie(new Cookie("EOP_BFF_SESSION_TEST", unknown)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void duplicateOpaqueCookiesMustNotAuthenticate() throws Exception {
        String value = createBrowserSessionCookie();
        mockMvc.perform(get("/bff/security-test/authenticated")
                        .cookie(new Cookie("EOP_BFF_SESSION_TEST", value),
                                new Cookie("EOP_BFF_SESSION_TEST", value)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void validOpaqueCookieAuthenticatesTheActiveServerSideSession() throws Exception {
        String value = createBrowserSessionCookie();
        mockMvc.perform(get("/bff/security-test/authenticated")
                        .cookie(new Cookie("EOP_BFF_SESSION_TEST", value)))
                .andExpect(status().isOk())
                .andExpect(content().string("bff-authenticated"));
    }

    @Test
    void revokedOpaqueCookieMustNotAuthenticate() throws Exception {
        String value = createBrowserSessionCookie();
        byte[] hash = sessionCookieCodec.hash(value).orElseThrow();
        assertTrue(browserSessions.revokeLocalBrowserSession(hash, Instant.now()));

        mockMvc.perform(get("/bff/security-test/authenticated")
                        .cookie(new Cookie("EOP_BFF_SESSION_TEST", value)))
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
    void diagnosticMustReportTheEffectiveBffCsrfComponents() throws Exception {
        SecurityFilterChain bffChain = filterChainProxy.getFilterChains().stream()
                .filter(chain -> chain.getFilters().stream().anyMatch(CsrfFilter.class::isInstance))
                .filter(chain -> chain.getFilters().stream()
                        .anyMatch(filter -> filter instanceof BffRequestOriginFilter))
                .findFirst()
                .orElseThrow();

        CsrfFilter csrfFilter = (CsrfFilter) bffChain.getFilters().stream()
                .filter(CsrfFilter.class::isInstance)
                .findFirst()
                .orElseThrow();

        try {
            var repositoryField = CsrfFilter.class.getDeclaredField("tokenRepository");
            repositoryField.setAccessible(true);
            var handlerField = CsrfFilter.class.getDeclaredField("requestHandler");
            handlerField.setAccessible(true);
            System.err.printf("CSRF_RUNTIME repository=%s handler=%s chain=%s%n",
                    repositoryField.get(csrfFilter).getClass().getName(),
                    handlerField.get(csrfFilter).getClass().getName(),
                    bffChain.getClass().getName());
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError("Unable to inspect effective CSRF components", exception);
        }
    }

    @Test
    void csrfCookieMustBeReadableByAngularFromTheApplicationRoot() throws Exception {
        String sessionCookie = createBrowserSessionCookie();

        var result = mockMvc.perform(get("/bff/security-test/csrf")
                        .cookie(new Cookie("EOP_BFF_SESSION_TEST", sessionCookie)))
                .andExpect(status().isOk())
                .andReturn();

        var response = result.getResponse();
        System.err.printf(
                "CSRF_DIAGNOSTIC status=%d servletVersion=%d.%d headerNames=%s setCookieHeaders=%s cookies=%s bodyLength=%d%n",
                response.getStatus(),
                result.getRequest().getServletContext().getMajorVersion(),
                result.getRequest().getServletContext().getMinorVersion(),
                response.getHeaderNames(),
                response.getHeaders("Set-Cookie"),
                java.util.Arrays.stream(response.getCookies())
                        .map(cookie -> cookie.getName()
                                + ";path=" + cookie.getPath()
                                + ";httpOnly=" + cookie.isHttpOnly()
                                + ";secure=" + cookie.getSecure())
                        .toList(),
                response.getContentAsString().length()
        );

        String setCookie = response.getHeader("Set-Cookie");
        org.junit.jupiter.api.Assertions.assertNotNull(setCookie);
        org.junit.jupiter.api.Assertions.assertTrue(setCookie.startsWith("XSRF-TOKEN="));

        Cookie csrfCookie = response.getCookie("XSRF-TOKEN");
        org.junit.jupiter.api.Assertions.assertNotNull(csrfCookie);
        org.junit.jupiter.api.Assertions.assertEquals("/", csrfCookie.getPath());
        org.junit.jupiter.api.Assertions.assertEquals("Strict", csrfCookie.getAttribute("SameSite"));
        org.junit.jupiter.api.Assertions.assertFalse(csrfCookie.isHttpOnly());
        org.junit.jupiter.api.Assertions.assertFalse(setCookie.contains("Path=/bff"));
    }

    @Test
    void angularReadableCookieTokenMustBeAcceptedInTheXsrfHeader() throws Exception {
        String sessionCookie = createBrowserSessionCookie();

        var tokenResponse = mockMvc.perform(get("/bff/security-test/csrf")
                        .cookie(new Cookie("EOP_BFF_SESSION_TEST", sessionCookie)))
                .andExpect(status().isOk())
                .andReturn();

        Cookie csrfCookie = tokenResponse.getResponse().getCookie("XSRF-TOKEN");
        org.junit.jupiter.api.Assertions.assertNotNull(csrfCookie);
        org.junit.jupiter.api.Assertions.assertFalse(csrfCookie.isHttpOnly());

        mockMvc.perform(post("/bff/security-test/csrf")
                        .cookie(new Cookie("EOP_BFF_SESSION_TEST", sessionCookie), csrfCookie)
                        .header("Origin", ALLOWED_ORIGIN)
                        .header("X-XSRF-TOKEN", csrfCookie.getValue()))
                .andExpect(status().isOk())
                .andExpect(content().string("bff-csrf-accepted"));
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

    private String createBrowserSessionCookie() {
        Instant now = Instant.now();
        AccountSessionCredentials credentials = new AccountSessionCredentials(
                "https://issuer.example/realm",
                "bff-security-test-subject",
                "enterprise-order-platform-web",
                "realm",
                "access-token-for-bff-test".getBytes(StandardCharsets.UTF_8),
                "refresh-token-for-bff-test".getBytes(StandardCharsets.UTF_8),
                now.plusSeconds(300),
                now.plusSeconds(1800)
        );
        CreatedBrowserSession created = browserSessions.create(
                credentials, now, Duration.ofHours(1)
        );
        return created.cookieValue();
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

        @GetMapping("/bff/security-test/authenticated")
        String bffAuthenticated(Authentication authentication) {
            return authentication.getPrincipal() instanceof BrowserSessionPrincipal
                    ? "bff-authenticated" : "unexpected-principal";
        }

        @GetMapping("/bff/security-test/csrf")
        String csrfToken(CsrfToken csrfToken) {
            return csrfToken.getToken();
        }

        @PostMapping("/bff/security-test/csrf")
        String csrfProtectedPost() {
            return "bff-csrf-accepted";
        }
    }
}
