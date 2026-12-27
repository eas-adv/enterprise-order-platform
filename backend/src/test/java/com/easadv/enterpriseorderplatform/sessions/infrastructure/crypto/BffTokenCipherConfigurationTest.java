package com.easadv.enterpriseorderplatform.sessions.infrastructure.crypto;

import com.easadv.enterpriseorderplatform.sessions.application.contract.TokenCipher;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionCredentialIssuer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

class BffTokenCipherConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(BffTokenCipherConfiguration.class);

    @Test
    void doesNotCreateTokenCipherWhileBffIsDisabled() {
        contextRunner.run(context ->
                assertThat(context).doesNotHaveBean(TokenCipher.class)
                        .doesNotHaveBean(BrowserSessionCredentialIssuer.class));
    }

    @Test
    void requiresAnExplicitEncryptionKeyWhenBffIsEnabled() {
        contextRunner
                .withPropertyValues("app.bff.enabled=true")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void createsTokenCipherWhenBffIsEnabledWithAValidExternalKey() {
        String key = Base64.getEncoder().encodeToString(new byte[32]);

        contextRunner
                .withPropertyValues(
                        "app.bff.enabled=true",
                        "app.bff.token-encryption-key=" + key
                )
                .run(context -> assertThat(context)
                        .hasNotFailed()
                        .hasSingleBean(TokenCipher.class)
                        .hasSingleBean(BrowserSessionCredentialIssuer.class));
    }

    @Test
    void rejectsAnInvalidEncryptionKeyWhenBffIsEnabled() {
        contextRunner
                .withPropertyValues(
                        "app.bff.enabled=true",
                        "app.bff.token-encryption-key=not-base64"
                )
                .run(context -> assertThat(context).hasFailed());
    }
}
