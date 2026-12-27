package com.easadv.enterpriseorderplatform.sessions.application.contract;

import java.time.Instant;
import java.util.UUID;

/** Account token custody record. Both token values must already be authenticated ciphertext. */
public record AccountSessionRecord(
        UUID id,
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
        Instant createdAt,
        Instant updatedAt
) {
    public AccountSessionRecord {
        if (id == null || browserSessionId == null || blank(issuer) || blank(subject)
                || blank(clientId) || blank(realm) || accessTokenCiphertext == null
                || accessTokenCiphertext.length == 0 || refreshTokenCiphertext == null
                || refreshTokenCiphertext.length == 0 || blank(encryptionKeyId)
                || accessTokenExpiresAt == null || createdAt == null || updatedAt == null
                || updatedAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("Invalid account session record");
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
