package com.easadv.enterpriseorderplatform.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.ClientRegistrations;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;

/**
 * Server-side OIDC registrations used by the BFF.
 *
 * <p>The registrations are deliberately absent unless both the BFF and its OIDC
 * client integration are explicitly enabled. Client secrets are supplied only
 * through process environment variables and are never stored in application
 * configuration.</p>
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "app.bff", name = "enabled", havingValue = "true")
@ConditionalOnProperty(prefix = "app.bff.oauth2-client", name = "enabled", havingValue = "true")
public class BffOAuth2ClientConfiguration {

    static final String CUSTOMER_REGISTRATION_ID = "customer-bff";
    static final String STAFF_REGISTRATION_ID = "staff-bff";

    @Bean
    ClientRegistrationRepository bffClientRegistrationRepository(
            @Value("${app.security.customer.issuer-uri}") String customerIssuer,
            @Value("${app.security.staff.issuer-uri}") String staffIssuer,
            @Value("${KEYCLOAK_BFF_CUSTOMER_CLIENT_SECRET}") String customerClientSecret,
            @Value("${KEYCLOAK_BFF_STAFF_CLIENT_SECRET}") String staffClientSecret
    ) {
        ClientRegistration customer = registration(
                CUSTOMER_REGISTRATION_ID,
                customerIssuer,
                "enterprise-order-platform-bff-customer",
                customerClientSecret,
                "http://localhost:8080/login/oauth2/code/customer-bff",
                "Enterprise Order Platform Customer"
        );
        ClientRegistration staff = registration(
                STAFF_REGISTRATION_ID,
                staffIssuer,
                "enterprise-order-platform-bff-staff",
                staffClientSecret,
                "http://localhost:8080/login/oauth2/code/staff-bff",
                "Enterprise Order Platform Staff"
        );

        return new InMemoryClientRegistrationRepository(customer, staff);
    }

    private ClientRegistration registration(
            String registrationId,
            String issuer,
            String clientId,
            String clientSecret,
            String redirectUri,
            String clientName
    ) {
        return ClientRegistrations.fromIssuerLocation(issuer)
                .registrationId(registrationId)
                .clientId(clientId)
                .clientSecret(clientSecret)
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri(redirectUri)
                .scope("openid", "profile", "email")
                .clientName(clientName)
                .clientSettings(ClientRegistration.ClientSettings.builder()
                        .requireProofKey(true)
                        .build())
                .build();
    }
}
