package com.easadv.enterpriseorderplatform.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApiAudienceValidatorTest {

    private final ApiAudienceValidator validator =
            new ApiAudienceValidator("enterprise-order-platform-api");

    @Test
    void shouldAcceptTokenContainingExpectedAudience() {
        Jwt jwt = jwtWithAudience(List.of(
                "account",
                "enterprise-order-platform-api"
        ));

        assertFalse(validator.validate(jwt).hasErrors());
    }

    @Test
    void shouldRejectTokenWithoutExpectedAudience() {
        Jwt jwt = jwtWithAudience(List.of("account"));

        assertTrue(validator.validate(jwt).hasErrors());
    }

    @Test
    void shouldRejectTokenWithoutAudience() {
        Jwt jwt = jwtWithAudience(List.of());

        assertTrue(validator.validate(jwt).hasErrors());
    }

    private Jwt jwtWithAudience(List<String> audience) {
        return Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .claim("iss", "http://localhost:8081/realms/enterprise-order-platform")
                .audience(audience)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
    }
}
