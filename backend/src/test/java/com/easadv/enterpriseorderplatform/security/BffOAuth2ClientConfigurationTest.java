package com.easadv.enterpriseorderplatform.security;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;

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
    void oidcClientRegistrationsRemainDisabledWhenBffCapabilityIsDisabled() {
        contextRunner
                .withPropertyValues("app.bff.oauth2-client.enabled=true")
                .run(context -> assertThat(context)
                        .doesNotHaveBean(ClientRegistrationRepository.class));
    }
}
