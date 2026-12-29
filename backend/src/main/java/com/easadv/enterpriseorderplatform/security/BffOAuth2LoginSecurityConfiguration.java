package com.easadv.enterpriseorderplatform.security;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestRedirectFilter;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestCustomizers;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;

import java.time.Duration;

/**
 * Stateless security chain dedicated to the BFF authorization-code start and callback paths.
 *
 * <p>It is ordered before the BFF cookie chain and the bearer API chain. OAuth2 login
 * state is stored by the encrypted JDBC authorization-request repository, while the
 * authorized client exists only as a callback-request attribute.</p>
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "app.bff", name = "enabled", havingValue = "true")
@ConditionalOnProperty(prefix = "app.bff.oauth2-client", name = "enabled", havingValue = "true")
public class BffOAuth2LoginSecurityConfiguration {

    @Bean
    @Order(0)
    SecurityFilterChain bffOAuth2LoginFilterChain(
            HttpSecurity http,
            BffOAuth2AuthorizationRequestRepository authorizationRequests,
            BffRequestScopedAuthorizedClientRepository authorizedClients,
            BffOAuth2LoginSuccessHandler successHandler,
            OAuth2AuthorizationRequestResolver bffAuthorizationRequestResolver,
            @Value("${app.security.cors.allowed-origin}") String allowedOrigin,
            @Value("${app.bff.oauth2-client.transaction-cookie.name:__Host-eop_oidc_tx}") String transactionCookieName,
            @Value("${app.bff.oauth2-client.transaction-cookie.secure:true}") boolean transactionCookieSecure
    ) throws Exception {
        AuthenticationFailureHandler failureHandler = (request, response, exception) -> {
            clearTransactionCookie(response, transactionCookieName, transactionCookieSecure);
            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
            response.setHeader(HttpHeaders.PRAGMA, "no-cache");
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
        };

        return http
                .securityMatcher("/oauth2/authorization/**", "/login/oauth2/code/**")
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.disable())
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable())
                .authorizeHttpRequests(authorize -> authorize
                        .anyRequest().permitAll())
                .addFilterBefore(new BffRequestOriginFilter(allowedOrigin, true), OAuth2AuthorizationRequestRedirectFilter.class)
                .oauth2Login(oauth2 -> oauth2
                        .authorizationEndpoint(endpoint -> endpoint
                                .authorizationRequestRepository(authorizationRequests)
                                .authorizationRequestResolver(bffAuthorizationRequestResolver))
                        .authorizedClientRepository(authorizedClients)
                        .successHandler(successHandler)
                        .failureHandler(failureHandler))
                .build();
    }

    @Bean
    OAuth2AuthorizationRequestResolver bffAuthorizationRequestResolver(
            ClientRegistrationRepository clientRegistrations
    ) {
        DefaultOAuth2AuthorizationRequestResolver resolver =
                new DefaultOAuth2AuthorizationRequestResolver(clientRegistrations, "/oauth2/authorization");
        var pkceCustomizer = OAuth2AuthorizationRequestCustomizers.withPkce();
        resolver.setAuthorizationRequestCustomizer(builder -> {
            pkceCustomizer.accept(builder);
            builder.additionalParameters(parameters -> parameters.put("prompt", "login"));
        });
        return resolver;
    }

    private static void clearTransactionCookie(
            HttpServletResponse response,
            String cookieName,
            boolean secure
    ) {
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(cookieName, "")
                .httpOnly(true)
                .secure(secure)
                .sameSite("Lax")
                .path("/")
                .maxAge(Duration.ZERO)
                .build()
                .toString());
    }
}
