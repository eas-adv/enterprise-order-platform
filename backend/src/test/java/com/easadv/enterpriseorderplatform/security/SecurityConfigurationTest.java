package com.easadv.enterpriseorderplatform.security;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationManagerResolver;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SecurityConfigurationTest {

    private static final String CUSTOMER_ISSUER =
            "http://localhost:8081/realms/enterprise-order-platform-customers";
    private static final String STAFF_ISSUER =
            "http://localhost:8081/realms/enterprise-order-platform";

    private final SecurityConfiguration configuration = new SecurityConfiguration();

    @Test
    void resolvesOnlyTheExplicitlyConfiguredCustomerAndStaffIssuers() {
        AuthenticationManagerResolver<HttpServletRequest> resolver =
                resolver();

        assertNotNull(resolver.resolve(requestWithIssuer(CUSTOMER_ISSUER)));
        assertNotNull(resolver.resolve(requestWithIssuer(STAFF_ISSUER)));
    }

    @Test
    void rejectsAnIssuerOutsideTheAllowlist() {
        AuthenticationManagerResolver<HttpServletRequest> resolver =
                resolver();

        assertThrows(
                OAuth2AuthenticationException.class,
                () -> resolver.resolve(requestWithIssuer(
                        "https://untrusted.example/realms/attacker"
                ))
        );
    }

    private AuthenticationManagerResolver<HttpServletRequest> resolver() {
        return configuration.authenticationManagerResolver(
                CUSTOMER_ISSUER,
                CUSTOMER_ISSUER + "/protocol/openid-connect/certs",
                "enterprise-order-platform-customers-api",
                STAFF_ISSUER,
                STAFF_ISSUER + "/protocol/openid-connect/certs",
                "enterprise-order-platform-staff-api"
        );
    }

    private MockHttpServletRequest requestWithIssuer(String issuer) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + jwtWithIssuer(issuer));
        return request;
    }

    private String jwtWithIssuer(String issuer) {
        String header = encode("{\"alg\":\"RS256\",\"typ\":\"JWT\"}");
        String payload = encode("{\"iss\":\"" + issuer + "\"}");
        return header + "." + payload + ".AA";
    }

    private String encode(String value) {
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
