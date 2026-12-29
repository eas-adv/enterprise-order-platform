package com.easadv.enterpriseorderplatform.sessions.application.contract;

import java.time.Instant;

/**
 * Short-lived input supplied only after the identity provider authentication flow
 * has validated the principal and token response. Token arrays are defensively copied.
 */
public record AccountSessionCredentials(
        String issuer,
        String subject,
        String clientId,
        String realm,
        byte[] accessToken,
        byte[] refreshToken,
        Instant accessTokenExpiresAt,
        Instant refreshTokenExpiresAt,
        String providerSessionId
) {
    public AccountSessionCredentials(
            String issuer, String subject, String clientId, String realm,
            byte[] accessToken, byte[] refreshToken,
            Instant accessTokenExpiresAt, Instant refreshTokenExpiresAt
    ) {
        this(issuer, subject, clientId, realm, accessToken, refreshToken,
                accessTokenExpiresAt, refreshTokenExpiresAt, null);
    }

    public AccountSessionCredentials {
        if (blank(issuer) || blank(subject) || blank(clientId) || blank(realm)
                || accessToken == null || accessToken.length == 0
                || refreshToken == null || refreshToken.length == 0
                || accessTokenExpiresAt == null
                || (providerSessionId != null && !providerSessionId.matches("[A-Fa-f0-9-]{36}"))) {
            throw new IllegalArgumentException("Invalid authenticated account credentials");
        }
        accessToken = accessToken.clone();
        refreshToken = refreshToken.clone();
    }

    @Override
    public byte[] accessToken() {
        return accessToken.clone();
    }

    @Override
    public byte[] refreshToken() {
        return refreshToken.clone();
    }

    @Override
    public String toString() {
        return "AccountSessionCredentials[issuer=<redacted>, subject=<redacted>, tokens=<redacted>]";
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}