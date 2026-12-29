package com.easadv.enterpriseorderplatform.sessions.application.contract;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Authoritative, non-secret browser context returned by the BFF session endpoint. */
public record BrowserSessionContext(
        UUID browserSessionId, UUID activeAccountId, long contextVersion,
        Instant expiresAt, List<BrowserSessionAccount> accounts
) {
    public BrowserSessionContext {
        if (browserSessionId == null || contextVersion < 1 || expiresAt == null || accounts == null
                || (activeAccountId == null && accounts.stream().anyMatch(BrowserSessionAccount::active))
                || (activeAccountId != null && accounts.stream().noneMatch(account -> account.active()
                    && account.accountId().equals(activeAccountId)))) {
            throw new IllegalArgumentException("Invalid browser session context");
        }
        accounts = List.copyOf(accounts);
    }
}
