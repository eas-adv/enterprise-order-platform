package com.easadv.enterpriseorderplatform.security;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationManagerResolver;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.oauth2.server.resource.authentication.BearerTokenAuthenticationToken;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertThrows;

class SecurityConfigurationTest {

    private static final String CUSTOMER_ISSUER =
            "http://localhost:8081/realms/enterprise-order-platform-customers";
    private static final String STAFF_ISSUER =
            "http://localhost:8081/realms/enterprise-order-platform";

    private final SecurityConfiguration configuration = new SecurityConfiguration();

    @Test
    void rejectsAnIssuerOutsideTheExplicitAllowlistBeforeDecoderInvocation() {
        AuthenticationManagerResolver<HttpServletRequest> resolver = resolver();
        AuthenticationManager manager = resolver.resolve(new MockHttpServletRequest());

        assertThrows(
                InvalidBearerTokenException.class,
                () -> manager.authenticate(new BearerTokenAuthenticationToken(
                        jwtWithIssuer("https://untrusted.example/realms/attacker")
                ))
        );
    }

    @Test
    void rejectsConfigurationThatUsesTheSameIssuerForBothPopulations() {
        org.junit.jupiter.api.Assertions.assertThrows(
                IllegalStateException.class,
                () -> configuration.authenticationManagerResolver(
                        CUSTOMER_ISSUER,
                        CUSTOMER_ISSUER + "/protocol/openid-connect/certs",
                        "enterprise-order-platform-customers-api",
                        CUSTOMER_ISSUER,
                        CUSTOMER_ISSUER + "/protocol/openid-connect/certs",
                        "enterprise-order-platform-staff-api"
                )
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
