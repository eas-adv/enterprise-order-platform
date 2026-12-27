package com.easadv.enterpriseorderplatform.sessions.application.contract;

import java.util.UUID;

/** The raw cookie credential is returned once to the HTTP boundary and must never be logged. */
public record CreatedBrowserSession(
        UUID browserSessionId,
        UUID activeAccountSessionId,
        String cookieValue,
        long contextVersion
) {
    public CreatedBrowserSession {
        if (browserSessionId == null || activeAccountSessionId == null
                || cookieValue == null || cookieValue.isBlank() || contextVersion < 0) {
            throw new IllegalArgumentException("Invalid created browser session");
        }
    }

    @Override
    public String toString() {
        return "CreatedBrowserSession[browserSessionId=" + browserSessionId
                + ", activeAccountSessionId=" + activeAccountSessionId
                + ", cookieValue=<redacted>, contextVersion=" + contextVersion + "]";
    }
}