package com.easadv.enterpriseorderplatform.sessions.infrastructure.crypto;

import com.easadv.enterpriseorderplatform.sessions.application.contract.TokenCipher;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionCredentialIssuer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

/**
 * Creates the token cipher only when the BFF capability is explicitly enabled.
 *
 * <p>The key is supplied as Base64 through external secret configuration. No
 * development default or generated ephemeral key is accepted.</p>
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "app.bff", name = "enabled", havingValue = "true")
public class BffTokenCipherConfiguration {

    @Bean
    BrowserSessionCredentialIssuer browserSessionCredentialIssuer() {
        return new SecureBrowserSessionCredentialIssuer(new SecureRandom());
    }

    @Bean
    TokenCipher tokenCipher(
            @Value("${app.bff.token-encryption-key}") String encodedKey
    ) {
        final byte[] decodedKey;
        try {
            decodedKey = Base64.getDecoder().decode(encodedKey);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(
                    "BFF token encryption key must be valid Base64", exception
            );
        }

        try {
            return new AesGcmTokenCipher(decodedKey, new SecureRandom());
        } finally {
            Arrays.fill(decodedKey, (byte) 0);
        }
    }
}
