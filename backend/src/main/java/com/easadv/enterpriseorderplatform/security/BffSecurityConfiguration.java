package com.easadv.enterpriseorderplatform.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * Isolated cookie-security boundary for the BFF.
 *
 * <p>Until the opaque-cookie authentication filter and reviewed endpoints are
 * implemented, every BFF request remains unauthenticated and is rejected.
 * This chain never falls through to the bearer-token API chain.</p>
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
            @Value("${app.bff.cookie.secure:true}") boolean secureCookie
    ) throws Exception {
        CookieCsrfTokenRepository csrfTokenRepository =
                CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfTokenRepository.setCookiePath("/bff");
        csrfTokenRepository.setCookieCustomizer(cookie -> cookie
                .path("/bff")
                .secure(secureCookie)
                .sameSite("Strict"));

        return http
                .securityMatcher("/bff/**")
                .cors(cors -> cors.configurationSource(bffCorsConfigurationSource))
                .csrf(csrf -> csrf.csrfTokenRepository(csrfTokenRepository))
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
                        .anyRequest().authenticated())
                .addFilterBefore(new BffRequestOriginFilter(allowedOrigin), CsrfFilter.class)
                .build();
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
