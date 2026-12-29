package com.easadv.enterpriseorderplatform.security.api;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CurrentAuthenticationContextControllerTest {

    @Test
    void returnsOnlySafeIdentityAndAllowlistedRealmRoles() {
        Instant now = Instant.parse("2026-12-28T12:00:00Z");
        Jwt jwt = Jwt.withTokenValue("never-return-this-token")
                .header("alg", "none")
                .subject("provider-subject-not-returned")
                .issuer("https://identity.example/realms/customers")
                .issuedAt(now.minusSeconds(30))
                .expiresAt(now.plusSeconds(300))
                .claim("preferred_username", "customer.test")
                .build();
        JwtAuthenticationToken authentication = new JwtAuthenticationToken(jwt, List.of(
                new SimpleGrantedAuthority("ROLE_CUSTOMER"),
                new SimpleGrantedAuthority("ROLE_ADMINISTRATOR"),
                new SimpleGrantedAuthority("SCOPE_profile")
        ));

        var response = new CurrentAuthenticationContextController(
                "https://identity.example/realms/customers",
                "https://identity.example/realms/staff").getContext(jwt, authentication);

        assertThat(response.getBody().username()).isEqualTo("customer.test");
        assertThat(response.getBody().issuer()).isEqualTo("https://identity.example/realms/customers");
        assertThat(response.getBody().roles()).containsExactly("CUSTOMER");
        assertThat(response.getHeaders().getCacheControl()).contains("no-store");
    }
}
