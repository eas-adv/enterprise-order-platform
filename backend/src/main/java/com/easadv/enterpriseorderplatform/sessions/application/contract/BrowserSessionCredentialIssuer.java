package com.easadv.enterpriseorderplatform.sessions.application.contract;

/** Issues high-entropy opaque browser credentials and their persistence-safe hashes. */
public interface BrowserSessionCredentialIssuer {

    IssuedBrowserSessionCredential issue();
}
