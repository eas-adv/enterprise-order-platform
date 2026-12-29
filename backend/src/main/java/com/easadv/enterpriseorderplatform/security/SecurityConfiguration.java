package com.easadv.enterpriseorderplatform.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.annotation.Order;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationManagerResolver;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider;
import org.springframework.security.oauth2.server.resource.authentication.JwtIssuerAuthenticationManagerResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;
import java.util.Objects;
import java.util.Map;

@Configuration
@EnableMethodSecurity
public class SecurityConfiguration {

    @Bean
    AuthenticationManagerResolver<HttpServletRequest> authenticationManagerResolver(
            @Value("${app.security.customer.issuer-uri}") String customerIssuer,
            @Value("${app.security.customer.jwk-set-uri}") String customerJwkSetUri,
            @Value("${app.security.customer.audience}") String customerAudience,
            @Value("${app.security.staff.issuer-uri}") String staffIssuer,
            @Value("${app.security.staff.jwk-set-uri}") String staffJwkSetUri,
            @Value("${app.security.staff.audience}") String staffAudience
    ) {
        if (customerIssuer.equals(staffIssuer)) {
            throw new IllegalStateException(
                    "Customer and staff Keycloak issuers must be different"
            );
        }

        Map<String, AuthenticationManager> managers = Map.of(
                customerIssuer,
                authenticationManager(
                        customerIssuer,
                        customerJwkSetUri,
                        customerAudience,
                        KeycloakRealmRoleConverter.CUSTOMER_ROLES
                ),
                staffIssuer,
                authenticationManager(
                        staffIssuer,
                        staffJwkSetUri,
                        staffAudience,
                        KeycloakRealmRoleConverter.STAFF_ROLES
                )
        );

        // The map is an explicit issuer allowlist. The JWT is still fully
        // signature-, issuer-, timestamp- and audience-validated by its decoder.
        return new JwtIssuerAuthenticationManagerResolver(managers::get);
    }

    NimbusJwtDecoder jwtDecoder(
            String jwkSetUri,
            String issuer,
            String audience
    ) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder
                .withJwkSetUri(jwkSetUri)
                .build();

        OAuth2TokenValidator<Jwt> validator =
                new DelegatingOAuth2TokenValidator<>(
                        JwtValidators.createDefaultWithIssuer(issuer),
                        new ApiAudienceValidator(audience)
                );

        decoder.setJwtValidator(validator);
        return decoder;
    }

    private AuthenticationManager authenticationManager(
            String issuer,
            String jwkSetUri,
            String audience,
            java.util.Set<String> allowedRoles
    ) {
        NimbusJwtDecoder decoder = jwtDecoder(jwkSetUri, issuer, audience);

        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setPrincipalClaimName("preferred_username");
        converter.setJwtGrantedAuthoritiesConverter(
                new KeycloakRealmRoleConverter(allowedRoles)
        );

        JwtAuthenticationProvider provider = new JwtAuthenticationProvider(decoder);
        provider.setJwtAuthenticationConverter(converter);

        return provider::authenticate;
    }

    @Bean
    @Order(2)
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            AuthenticationManagerResolver<HttpServletRequest> authenticationManagerResolver,
            @Qualifier("corsConfigurationSource") CorsConfigurationSource corsConfigurationSource,
            @Value("${app.bff.enabled:false}") boolean bffEnabled,
            @Value("${app.bff.cookie.secure:true}") boolean secureBffCookie,
            @Value("${app.security.cors.allowed-origin}") String allowedOrigin,
            ObjectProvider<BffSessionCookieCodec> sessionCookieCodecs,
            ObjectProvider<com.easadv.enterpriseorderplatform.sessions.application.BrowserSessionApplicationService> browserSessions,
            ObjectProvider<com.easadv.enterpriseorderplatform.sessions.application.AccountSessionTokenRefreshService> tokenRefreshServices
    ) throws Exception {
        HttpSecurity configured = http
                .csrf(csrf -> {
                    if (bffEnabled) {
                        CookieCsrfTokenRepository csrfTokenRepository =
                                CookieCsrfTokenRepository.withHttpOnlyFalse();
                        csrfTokenRepository.setCookiePath("/");
                        csrfTokenRepository.setCookieCustomizer(cookie -> cookie
                                .path("/")
                                .secure(secureBffCookie)
                                .sameSite("Strict"));
                        csrf.csrfTokenRepository(csrfTokenRepository)
                                .csrfTokenRequestHandler(new BffSpaCsrfTokenRequestHandler());
                    } else {
                        csrf.disable();
                    }
                })
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/actuator/health").permitAll()
                        .requestMatchers("/v3/api-docs", "/v3/api-docs/**", "/v3/api-docs.yaml")
                        .hasRole("ADMINISTRATOR")
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().denyAll())
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .authenticationManagerResolver(authenticationManagerResolver));

        configured.headers(headers -> headers
                .addHeaderWriter(new StaticHeadersWriter(
                        "Content-Security-Policy",
                        "default-src 'none'; frame-ancestors 'none'; base-uri 'none'"))
                .addHeaderWriter(new StaticHeadersWriter("Referrer-Policy", "no-referrer"))
                .addHeaderWriter(new StaticHeadersWriter(
                        "Permissions-Policy", "camera=(), microphone=(), geolocation=()")));

        if (bffEnabled) {
            BffApiAuthenticationFilter bffApiFilter = new BffApiAuthenticationFilter(
                    Objects.requireNonNull(sessionCookieCodecs.getIfAvailable(),
                            "BFF session cookie codec is required when BFF is enabled"),
                    Objects.requireNonNull(browserSessions.getIfAvailable(),
                            "BFF browser session service is required when BFF is enabled"),
                    tokenRefreshServices
            );
            configured.addFilterBefore(new BffRequestOriginFilter(allowedOrigin), CsrfFilter.class);
            configured.addFilterBefore(bffApiFilter, BearerTokenAuthenticationFilter.class);
        }
        return configured.build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(
            @Value("${app.security.cors.allowed-origin}") String allowedOrigin,
            @Value("${app.bff.enabled:false}") boolean bffEnabled
    ) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(List.of(allowedOrigin));
        configuration.setAllowedMethods(
                List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
        );
        configuration.setAllowedHeaders(bffEnabled
                ? List.of("Content-Type", "Accept", "Idempotency-Key",
                    "X-EOP-Context-Version", "X-XSRF-TOKEN", "X-Requested-With")
                : List.of("Authorization", "Content-Type", "Accept", "Idempotency-Key"));
        configuration.setAllowCredentials(bffEnabled);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source =
                new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", configuration);
        return source;
    }
}
