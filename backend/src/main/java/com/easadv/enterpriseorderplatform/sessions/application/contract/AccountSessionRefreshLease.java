package com.easadv.enterpriseorderplatform.sessions.application.contract;

import java.time.Instant;
import java.util.UUID;

/**
 * Ciphertext-only snapshot returned after atomically claiming a refresh lease.
 * The lease identifier is a coordination token, not an authentication credential.
 */
public record AccountSessionRefreshLease(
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
        long rowVersion,
        UUID leaseId,
        Instant leaseUntil
) {
    public AccountSessionRefreshLease {
        if (accountSessionId == null || browserSessionId == null
                || blank(issuer) || blank(subject) || blank(clientId) || blank(realm)
                || accessTokenCiphertext == null || accessTokenCiphertext.length == 0
                || refreshTokenCiphertext == null || refreshTokenCiphertext.length == 0
                || blank(encryptionKeyId) || accessTokenExpiresAt == null
                || rowVersion < 0 || leaseId == null || leaseUntil == null) {
            throw new IllegalArgumentException("Invalid account refresh lease");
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
