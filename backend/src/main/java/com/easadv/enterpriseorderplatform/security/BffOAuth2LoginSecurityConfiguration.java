package com.easadv.enterpriseorderplatform.security;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletRequest;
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
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestRedirectFilter;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestCustomizers;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import org.springframework.web.util.UriComponentsBuilder;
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
                .headers(headers -> headers
                        .addHeaderWriter(new StaticHeadersWriter("Cache-Control", "no-store"))
                        .addHeaderWriter(new StaticHeadersWriter("Pragma", "no-cache"))
                        .addHeaderWriter(new StaticHeadersWriter(
                                "Content-Security-Policy",
                                "default-src 'none'; frame-ancestors 'none'; base-uri 'none'"))
                        .addHeaderWriter(new StaticHeadersWriter("Referrer-Policy", "no-referrer"))
                        .addHeaderWriter(new StaticHeadersWriter(
                                "Permissions-Policy", "camera=(), microphone=(), geolocation=()")))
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
        DefaultOAuth2AuthorizationRequestResolver delegate =
                new DefaultOAuth2AuthorizationRequestResolver(clientRegistrations, "/oauth2/authorization");
        var pkceCustomizer = OAuth2AuthorizationRequestCustomizers.withPkce();
        delegate.setAuthorizationRequestCustomizer(builder -> {
            pkceCustomizer.accept(builder);
            builder.additionalParameters(parameters -> parameters.put("prompt", "login"));
        });

        return new OAuth2AuthorizationRequestResolver() {
            @Override
            public OAuth2AuthorizationRequest resolve(HttpServletRequest request) {
                return applySignupIntent(delegate.resolve(request), request);
            }

            @Override
            public OAuth2AuthorizationRequest resolve(HttpServletRequest request, String clientRegistrationId) {
                return applySignupIntent(delegate.resolve(request, clientRegistrationId), request);
            }

            private OAuth2AuthorizationRequest applySignupIntent(
                    OAuth2AuthorizationRequest authorizationRequest, HttpServletRequest request
            ) {
                if (authorizationRequest == null || !"create".equals(request.getParameter("prompt"))) {
                    return authorizationRequest;
                }
                if (!request.getRequestURI().endsWith("/customer-bff")) {
                    return null;
                }
                String signupAuthorizationUri = UriComponentsBuilder
                        .fromUriString(authorizationRequest.getAuthorizationRequestUri())
                        .replaceQueryParam("prompt", "create")
                        .build(true)
                        .toUriString();
                return OAuth2AuthorizationRequest.authorizationCode()
                        .authorizationUri(authorizationRequest.getAuthorizationUri())
                        .clientId(authorizationRequest.getClientId())
                        .redirectUri(authorizationRequest.getRedirectUri())
                        .scopes(authorizationRequest.getScopes())
                        .state(authorizationRequest.getState())
                        .authorizationRequestUri(signupAuthorizationUri)
                        .additionalParameters(parameters -> {
                            parameters.putAll(authorizationRequest.getAdditionalParameters());
                            parameters.put("prompt", "create");
                        })
                        .attributes(attributes -> {
                            attributes.putAll(authorizationRequest.getAttributes());
                            attributes.put(BffOAuth2AuthorizationRequestRepository.SIGNUP_INTENT_ATTRIBUTE, Boolean.TRUE);
                        })
                        .build();
            }
        };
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
