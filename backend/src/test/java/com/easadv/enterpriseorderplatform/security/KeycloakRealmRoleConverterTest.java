package com.easadv.enterpriseorderplatform.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KeycloakRealmRoleConverterTest {

    private final KeycloakRealmRoleConverter converter =
            new KeycloakRealmRoleConverter();

    @Test
    void shouldMapApprovedRealmRolesToSpringAuthorities() {
        Jwt jwt = jwtWithRoles(List.of(
                "CUSTOMER",
                "INVENTORY_OPERATOR",
                "FULFILLMENT_OPERATOR",
                "ADMINISTRATOR"
        ));

        Set<String> authorities = converter.convert(jwt).stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());

        assertEquals(Set.of(
                "ROLE_CUSTOMER",
                "ROLE_INVENTORY_OPERATOR",
                "ROLE_FULFILLMENT_OPERATOR",
                "ROLE_ADMINISTRATOR"
        ), authorities);
    }

    @Test
    void customerIssuerMustNeverGrantStaffAuthorities() {
        KeycloakRealmRoleConverter customerConverter =
                new KeycloakRealmRoleConverter(KeycloakRealmRoleConverter.CUSTOMER_ROLES);

        Set<String> authorities = customerConverter.convert(jwtWithRoles(List.of(
                "CUSTOMER",
                "INVENTORY_OPERATOR",
                "FULFILLMENT_OPERATOR",
                "ADMINISTRATOR"
        ))).stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());

        assertEquals(Set.of("ROLE_CUSTOMER"), authorities);
    }

    @Test
    void staffIssuerMustNeverGrantCustomerAuthority() {
        KeycloakRealmRoleConverter staffConverter =
                new KeycloakRealmRoleConverter(KeycloakRealmRoleConverter.STAFF_ROLES);

        Set<String> authorities = staffConverter.convert(jwtWithRoles(List.of(
                "CUSTOMER",
                "INVENTORY_OPERATOR",
                "FULFILLMENT_OPERATOR",
                "ADMINISTRATOR"
        ))).stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());

        assertEquals(Set.of(
                "ROLE_INVENTORY_OPERATOR",
                "ROLE_FULFILLMENT_OPERATOR",
                "ROLE_ADMINISTRATOR"
        ), authorities);
    }

    @Test
    void shouldIgnoreUnknownRealmRoles() {
        Jwt jwt = jwtWithRoles(List.of(
                "CUSTOMER",
                "UNKNOWN_ROLE"
        ));

        Set<String> authorities = converter.convert(jwt).stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());

        assertEquals(Set.of("ROLE_CUSTOMER"), authorities);
    }

    @Test
    void shouldReturnNoAuthoritiesWhenRealmRolesAreMissing() {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .claim("sub", "user-123")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();

        assertTrue(converter.convert(jwt).isEmpty());
    }

    private Jwt jwtWithRoles(List<String> roles) {
        return Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .claim("sub", "user-123")
                .claim("realm_access", Map.of("roles", roles))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
    }
}
