package com.easadv.enterpriseorderplatform.sessions.application.contract;

import java.time.Instant;
import java.util.UUID;

/** Locked ciphertext-only account snapshot for an in-place encryption-key rotation. */
public record AccountSessionTokenKeyRotation(
        UUID accountSessionId,
        UUID browserSessionId,
        String issuer,
        String subject,
        String clientId,
        String realm,
        byte[] accessTokenCiphertext,
        byte[] refreshTokenCiphertext,
        String encryptionKeyId,
        Instant accessTokenExpiresAt,
        Instant refreshTokenExpiresAt,
        long rowVersion
) {
    public AccountSessionTokenKeyRotation {
        if (accountSessionId == null || browserSessionId == null
                || blank(issuer) || blank(subject) || blank(clientId) || blank(realm)
                || accessTokenCiphertext == null || accessTokenCiphertext.length == 0
                || refreshTokenCiphertext == null || refreshTokenCiphertext.length == 0
                || blank(encryptionKeyId) || accessTokenExpiresAt == null || rowVersion < 0) {
            throw new IllegalArgumentException("Invalid account token key-rotation snapshot");
        }
        accessTokenCiphertext = accessTokenCiphertext.clone();
        refreshTokenCiphertext = refreshTokenCiphertext.clone();
    }

    @Override
    public byte[] accessTokenCiphertext() {
        return accessTokenCiphertext.clone();
    }

    @Override
    public byte[] refreshTokenCiphertext() {
        return refreshTokenCiphertext.clone();
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
