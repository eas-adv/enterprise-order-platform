package com.easadv.enterpriseorderplatform.sessions.application.contract;

import java.time.Instant;
import java.util.UUID;

/** Safe account metadata exposed to the browser; excludes subject and token material. */
public record BrowserSessionAccount(
        UUID accountId, String issuer, String realm, String status,
        Instant addedAt, Instant accessTokenExpiresAt, boolean active
) {
    public BrowserSessionAccount {
        if (accountId == null || issuer == null || issuer.isBlank()
                || realm == null || realm.isBlank() || status == null || status.isBlank()
                || addedAt == null || accessTokenExpiresAt == null) {
            throw new IllegalArgumentException("Invalid browser account summary");
        }
    }
}
