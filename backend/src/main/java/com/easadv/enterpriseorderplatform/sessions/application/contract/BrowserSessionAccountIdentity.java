package com.easadv.enterpriseorderplatform.sessions.application.contract;

import java.util.UUID;

/** Internal lookup result for a principal already registered in a browser session. */
public record BrowserSessionAccountIdentity(UUID accountId, String status, long rowVersion) {
    public BrowserSessionAccountIdentity {
        if (accountId == null || status == null || status.isBlank() || rowVersion < 0) {
            throw new IllegalArgumentException("Invalid existing browser account identity");
        }
    }
}
