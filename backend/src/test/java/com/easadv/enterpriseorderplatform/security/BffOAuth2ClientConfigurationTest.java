package com.easadv.enterpriseorderplatform.security;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class BffOAuth2ClientConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(BffOAuth2ClientConfiguration.class);

    @Test
    void bffSecurityCanBeEnabledWithoutEnablingOidcClientRegistrationsOrSupplyingSecrets() {
        contextRunner
                .withPropertyValues("app.bff.enabled=true")
                .run(context -> assertThat(context)
                        .doesNotHaveBean(ClientRegistrationRepository.class));
    }

    @Test
    void authorizationRequestResolverAlwaysRequiresExplicitLoginInteraction() {
        ClientRegistration registration = ClientRegistration.withRegistrationId("staff-bff")
                .clientId("staff-client")
                .clientSecret("test-secret")
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("http://localhost:8080/login/oauth2/code/staff-bff")
                .scope("openid", "profile")
                .authorizationUri("http://localhost:8081/authorize")
                .tokenUri("http://localhost:8081/token")
                .userInfoUri("http://localhost:8081/userinfo")
                .userNameAttributeName("sub")
                .clientName("Staff")
                .clientSettings(ClientRegistration.ClientSettings.builder().requireProofKey(true).build())
                .build();
        var resolver = new BffOAuth2LoginSecurityConfiguration()
                .bffAuthorizationRequestResolver(new InMemoryClientRegistrationRepository(registration));
        var request = new MockHttpServletRequest("GET", "/oauth2/authorization/staff-bff");

        var authorizationRequest = resolver.resolve(request);

        assertThat(authorizationRequest).isNotNull();
        assertThat(authorizationRequest.getAdditionalParameters()).containsEntry("prompt", "login")
                .containsKey("code_challenge")
                .containsEntry("code_challenge_method", "S256");
        assertThat(authorizationRequest.getAttributes()).containsKey("code_verifier");
    }

    @Test
    void oidcClientRegistrationsRemainDisabledWhenBffCapabilityIsDisabled() {
        contextRunner
                .withPropertyValues("app.bff.oauth2-client.enabled=true")
                .run(context -> assertThat(context)
                        .doesNotHaveBean(ClientRegistrationRepository.class));
    }
}
