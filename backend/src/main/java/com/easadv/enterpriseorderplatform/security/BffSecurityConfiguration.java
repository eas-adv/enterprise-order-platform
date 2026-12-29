package com.easadv.enterpriseorderplatform.security;

import com.easadv.enterpriseorderplatform.sessions.application.AccountSessionTokenRefreshService;
import com.easadv.enterpriseorderplatform.sessions.application.BrowserSessionApplicationService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * Isolated cookie-security boundary for the BFF.
 *
 * <p>Only a valid opaque browser-session cookie can authenticate this chain.
 * It never falls through to the bearer-token API chain.</p>
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "app.bff", name = "enabled", havingValue = "true")
public class BffSecurityConfiguration {

    @Bean
    @Order(1)
    SecurityFilterChain bffSecurityFilterChain(
            HttpSecurity http,
            @Qualifier("bffCorsConfigurationSource") CorsConfigurationSource bffCorsConfigurationSource,
            @Value("${app.security.cors.allowed-origin}") String allowedOrigin,
            @Value("${app.bff.cookie.secure:true}") boolean secureCookie,
            BffSessionCookieCodec sessionCookieCodec,
            BrowserSessionApplicationService browserSessions,
            ObjectProvider<AccountSessionTokenRefreshService> tokenRefreshServices
    ) throws Exception {
        CookieCsrfTokenRepository csrfTokenRepository =
                CookieCsrfTokenRepository.withHttpOnlyFalse();
        // Angular's default XSRF interceptor must be able to read this cookie
        // from the application root and send it to same-origin /bff/** requests.
        csrfTokenRepository.setCookiePath("/");
        csrfTokenRepository.setCookieCustomizer(cookie -> cookie
                .path("/")
                .secure(secureCookie)
                .sameSite("Strict"));

        return http
                .securityMatcher("/bff/**")
                .headers(headers -> headers
                        .addHeaderWriter(new StaticHeadersWriter(
                                "Content-Security-Policy",
                                "default-src 'none'; frame-ancestors 'none'; base-uri 'none'"))
                        .addHeaderWriter(new StaticHeadersWriter("Referrer-Policy", "no-referrer"))
                        .addHeaderWriter(new StaticHeadersWriter(
                                "Permissions-Policy", "camera=(), microphone=(), geolocation=()")))
                .cors(cors -> cors.configurationSource(bffCorsConfigurationSource))
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfTokenRepository)
                        .csrfTokenRequestHandler(new BffSpaCsrfTokenRequestHandler()))
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.disable())
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable())
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(HttpMethod.OPTIONS, "/bff/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/bff/csrf", "/bff/session").permitAll()
                        .requestMatchers(HttpMethod.POST, "/bff/accounts/authorize", "/bff/accounts/select", "/bff/logout").permitAll()
                        .requestMatchers(HttpMethod.DELETE, "/bff/accounts/**").permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(new BffRequestOriginFilter(allowedOrigin), CsrfFilter.class)
                .addFilterBefore(new BffSessionCookieAuthenticationFilter(
                        sessionCookieCodec, browserSessions, tokenRefreshServices
                ), AnonymousAuthenticationFilter.class)
                .build();
    }

    @Bean
    BffSessionCookieCodec bffSessionCookieCodec(
            @Value("${app.bff.cookie.name:__Host-eop_bff_session}") String cookieName,
            @Value("${app.bff.cookie.secure:true}") boolean secureCookie
    ) {
        return new BffSessionCookieCodec(cookieName, secureCookie);
    }

    @Bean
    CorsConfigurationSource bffCorsConfigurationSource(
            @Value("${app.security.cors.allowed-origin}") String allowedOrigin
    ) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(List.of(allowedOrigin));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of(
                "Content-Type", "Accept", "X-XSRF-TOKEN", "X-Requested-With"
        ));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/bff/**", configuration);
        return source;
    }
}