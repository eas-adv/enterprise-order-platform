package com.easadv.enterpriseorderplatform.sessions.infrastructure.crypto;

import com.easadv.enterpriseorderplatform.sessions.application.contract.TokenCipher;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionCredentialIssuer;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * Creates the BFF key ring only when the capability is explicitly enabled.
 * Key material is supplied by external secret management as a JSON map of key-id to Base64 AES-256 key.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "app.bff", name = "enabled", havingValue = "true")
public class BffTokenCipherConfiguration {

    @Bean
    @ConditionalOnMissingBean(ObjectMapper.class)
    ObjectMapper bffJackson2ObjectMapper() {
        return new ObjectMapper();
    }

    @Bean
    BrowserSessionCredentialIssuer browserSessionCredentialIssuer() {
        return new SecureBrowserSessionCredentialIssuer(new SecureRandom());
    }

    @Bean
    TokenCipher tokenCipher(
            @Value("${EOP_BFF_TOKEN_ENCRYPTION_ACTIVE_KEY_ID}") String activeKeyId,
            @Value("${EOP_BFF_TOKEN_ENCRYPTION_KEYS_JSON}") String encodedKeysJson,
            ObjectMapper objectMapper
    ) {
        final Map<String, String> encodedKeys;
        try {
            encodedKeys = objectMapper.readValue(encodedKeysJson, new TypeReference<>() { });
        } catch (Exception exception) {
            throw new IllegalStateException("BFF encryption key ring must be valid JSON", exception);
        }
        if (encodedKeys == null || encodedKeys.isEmpty()) {
            throw new IllegalStateException("BFF encryption key ring must contain at least one key");
        }

        Map<String, byte[]> decodedKeys = new HashMap<>();
        try {
            encodedKeys.forEach((keyId, encodedKey) -> {
                try {
                    byte[] decoded = Base64.getDecoder().decode(encodedKey);
                    if (decoded.length != 32) {
                        Arrays.fill(decoded, (byte) 0);
                        throw new IllegalStateException("Every BFF encryption key must be AES-256");
                    }
                    decodedKeys.put(keyId, decoded);
                } catch (IllegalArgumentException exception) {
                    throw new IllegalStateException("BFF encryption key ring contains invalid Base64", exception);
                }
            });
            return new KeyRingTokenCipher(decodedKeys, activeKeyId, new SecureRandom());
        } finally {
            decodedKeys.values().forEach(key -> Arrays.fill(key, (byte) 0));
        }
    }
}
