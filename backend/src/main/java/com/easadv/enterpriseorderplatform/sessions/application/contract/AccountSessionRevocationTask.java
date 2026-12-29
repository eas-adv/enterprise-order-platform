package com.easadv.enterpriseorderplatform.sessions.application.contract;

import java.util.UUID;

/** Leased work item for targeted provider-side session revocation. */
public record AccountSessionRevocationTask(
        UUID accountSessionId, UUID browserSessionId, String issuer, String subject,
        String clientId, String realm, String providerSessionId, UUID leaseId, long rowVersion
) {
    public AccountSessionRevocationTask {
        if (accountSessionId == null || browserSessionId == null || issuer == null || issuer.isBlank()
                || subject == null || subject.isBlank() || clientId == null || clientId.isBlank()
                || realm == null || realm.isBlank() || leaseId == null || rowVersion < 0) {
            throw new IllegalArgumentException("Invalid provider-session revocation task");
        }
    }

    @Override
    public String toString() {
        return "AccountSessionRevocationTask[accountSessionId=" + accountSessionId
                + ", providerIdentity=<redacted>, providerSessionId=<redacted>, leaseId=" + leaseId + "]";
    }
}
