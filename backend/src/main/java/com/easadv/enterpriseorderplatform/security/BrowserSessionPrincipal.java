package com.easadv.enterpriseorderplatform.security;

import java.util.UUID;

/** Minimal authenticated browser-session context; contains no provider tokens or cookie material. */
public record BrowserSessionPrincipal(
        UUID browserSessionId,
        UUID activeAccountSessionId,
        long contextVersion
) {
    public BrowserSessionPrincipal {
        if (browserSessionId == null || activeAccountSessionId == null || contextVersion < 1) {
            throw new IllegalArgumentException("Invalid authenticated browser session principal");
        }
    }
}