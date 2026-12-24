package com.easadv.enterpriseorderplatform.security;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public final class KeycloakRealmRoleConverter
        implements Converter<Jwt, Collection<GrantedAuthority>> {

    public static final Set<String> CUSTOMER_ROLES = Set.of("CUSTOMER");
    public static final Set<String> STAFF_ROLES = Set.of(
            "INVENTORY_OPERATOR",
            "FULFILLMENT_OPERATOR",
            "ADMINISTRATOR"
    );

    private static final Set<String> ALL_APPLICATION_ROLES = Set.of(
            "CUSTOMER",
            "INVENTORY_OPERATOR",
            "FULFILLMENT_OPERATOR",
            "ADMINISTRATOR"
    );

    private final Set<String> allowedRoles;

    public KeycloakRealmRoleConverter() {
        this(ALL_APPLICATION_ROLES);
    }

    public KeycloakRealmRoleConverter(Set<String> allowedRoles) {
        this.allowedRoles = Set.copyOf(allowedRoles);
    }

    @Override
    public Collection<GrantedAuthority> convert(Jwt jwt) {
        Object realmAccessClaim = jwt.getClaims().get("realm_access");

        if (!(realmAccessClaim instanceof Map<?, ?> realmAccess)) {
            return List.of();
        }

        Object rolesClaim = realmAccess.get("roles");

        if (!(rolesClaim instanceof Collection<?> roles)) {
            return List.of();
        }

        return roles.stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .filter(allowedRoles::contains)
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                .collect(Collectors.toUnmodifiableSet());
    }
}
