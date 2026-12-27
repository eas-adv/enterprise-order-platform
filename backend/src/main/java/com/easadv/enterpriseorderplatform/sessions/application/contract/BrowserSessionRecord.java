package com.easadv.enterpriseorderplatform.sessions.application.contract;

import java.time.Instant;
import java.util.UUID;

/** Safe persistence representation; cookieHash is always the SHA-256 digest, never the cookie. */
public record BrowserSessionRecord(
        UUID id,
        byte[] cookieHash,
        UUID activeAccountId,
        long contextVersion,
        Instant createdAt,
        Instant lastSeenAt,
        Instant expiresAt,
        Instant revokedAt
) {
    public BrowserSessionRecord {
        if (id == null || cookieHash == null || cookieHash.length != 32
                || contextVersion < 0 || createdAt == null || lastSeenAt == null
                || expiresAt == null || !expiresAt.isAfter(createdAt)
                || lastSeenAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("Invalid browser session record");
        }
        cookieHash = cookieHash.clone();
    }

    @Override
    public byte[] cookieHash() {
        return cookieHash.clone();
    }
}
