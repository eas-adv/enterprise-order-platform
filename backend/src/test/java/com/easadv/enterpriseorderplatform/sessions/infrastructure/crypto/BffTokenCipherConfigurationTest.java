package com.easadv.enterpriseorderplatform.sessions.infrastructure.crypto;

import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionCredentialIssuer;
import com.easadv.enterpriseorderplatform.sessions.application.contract.TokenCipher;
import org.junit.jupiter.api.Test;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

class BffTokenCipherConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(BffTokenCipherConfiguration.class)
            .withBean(ObjectMapper.class, ObjectMapper::new);

    @Test
    void doesNotCreateTokenCipherWhileBffIsDisabled() {
        contextRunner.run(context ->
                assertThat(context).doesNotHaveBean(TokenCipher.class)
                        .doesNotHaveBean(BrowserSessionCredentialIssuer.class));
    }

    @Test
    void requiresAnExplicitKeyRingWhenBffIsEnabled() {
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
                        "EOP_BFF_TOKEN_ENCRYPTION_ACTIVE_KEY_ID=key-v1",
                        "EOP_BFF_TOKEN_ENCRYPTION_KEYS_JSON={\"key-v1\":\"" + key + "\"}"
                )
                .run(context -> {
                    assertThat(context)
                            .hasNotFailed()
                            .hasSingleBean(TokenCipher.class)
                            .hasSingleBean(BrowserSessionCredentialIssuer.class);
                    assertThat(context.getBean(TokenCipher.class).activeKeyId()).isEqualTo("key-v1");
                });
    }

    @Test
    void rejectsAnInvalidEncryptionKeyWhenBffIsEnabled() {
        contextRunner
                .withPropertyValues(
                        "app.bff.enabled=true",
                        "app.bff.token-encryption.active-key-id=key-v1",
                        "app.bff.token-encryption.keys-json={\"key-v1\":\"not-base64\"}"
                )
                .run(context -> assertThat(context).hasFailed());
    }
}
