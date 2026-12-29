package com.easadv.enterpriseorderplatform.sessions.application.contract;

import java.time.Instant;
import java.util.UUID;

/** Encrypted access-token material for the active account, bound to a browser context version. */
public record ActiveAccountTokenContext(
        UUID browserSessionId,
        UUID accountSessionId,
        long contextVersion,
        String issuer,
        String subject,
        String clientId,
        String realm,
        byte[] accessTokenCiphertext,
        String encryptionKeyId,
        Instant accessTokenExpiresAt
) {
    public ActiveAccountTokenContext {
        if (browserSessionId == null || accountSessionId == null || contextVersion < 1
                || blank(issuer) || blank(subject) || blank(clientId) || blank(realm)
                || accessTokenCiphertext == null || accessTokenCiphertext.length == 0
                || blank(encryptionKeyId) || accessTokenExpiresAt == null) {
            throw new IllegalArgumentException("Invalid active account token context");
        }
        accessTokenCiphertext = accessTokenCiphertext.clone();
    }

    @Override
    public byte[] accessTokenCiphertext() {
        return accessTokenCiphertext.clone();
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
