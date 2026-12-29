package com.easadv.enterpriseorderplatform.sessions.application.contract;

/** Revokes exactly one provider-side user session identified by its validated OIDC sid. */
@FunctionalInterface
public interface ProviderSessionRevoker {
    void revoke(AccountSessionRevocationTask task);
}
