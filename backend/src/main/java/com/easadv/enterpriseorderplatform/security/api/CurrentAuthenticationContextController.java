package com.easadv.enterpriseorderplatform.security.api;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;

/** Safe identity summary for the BFF frontend; no token or provider subject is returned. */
@RestController
@RequestMapping("/api/auth")
@ConditionalOnProperty(prefix = "app.bff", name = "enabled", havingValue = "true")
public class CurrentAuthenticationContextController {

    private static final Set<String> CUSTOMER_AUTHORITIES = Set.of("ROLE_CUSTOMER");
    private static final Set<String> STAFF_AUTHORITIES = Set.of(
            "ROLE_INVENTORY_OPERATOR", "ROLE_FULFILLMENT_OPERATOR", "ROLE_ADMINISTRATOR");

    private final String customerIssuer;
    private final String staffIssuer;

    public CurrentAuthenticationContextController(
            @Value("${app.security.customer.issuer-uri}") String customerIssuer,
            @Value("${app.security.staff.issuer-uri}") String staffIssuer
    ) {
        this.customerIssuer = customerIssuer;
        this.staffIssuer = staffIssuer;
    }

    @GetMapping("/context")
    public ResponseEntity<CurrentAuthenticationContext> getContext(
            @AuthenticationPrincipal Jwt jwt,
            Authentication authentication
    ) {
        String username = jwt.getClaimAsString("preferred_username");
        if (username == null || username.isBlank()) {
            username = authentication.getName();
        }
        String issuer = jwt.getIssuer() == null ? "" : jwt.getIssuer().toString();
        Set<String> allowedAuthorities = issuer.equals(customerIssuer)
                ? CUSTOMER_AUTHORITIES
                : issuer.equals(staffIssuer) ? STAFF_AUTHORITIES : Set.of();
        List<String> roles = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(allowedAuthorities::contains)
                .map(authority -> authority.substring("ROLE_".length()))
                .sorted()
                .toList();

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new CurrentAuthenticationContext(username, issuer, roles));
    }

    public record CurrentAuthenticationContext(String username, String issuer, List<String> roles) {
        public CurrentAuthenticationContext {
            if (username == null || username.isBlank() || issuer == null || issuer.isBlank() || roles == null) {
                throw new IllegalArgumentException("Invalid current authentication context");
            }
            roles = List.copyOf(roles);
        }
    }
}
