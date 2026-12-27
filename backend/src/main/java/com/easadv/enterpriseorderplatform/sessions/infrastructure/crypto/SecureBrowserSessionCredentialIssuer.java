package com.easadv.enterpriseorderplatform.sessions.infrastructure.crypto;

import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionCredentialIssuer;
import com.easadv.enterpriseorderplatform.sessions.application.contract.IssuedBrowserSessionCredential;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Objects;

/**
 * Issues 256-bit opaque cookie values and SHA-256 hashes for database lookup.
 * The raw value is never persisted or logged by this component.
 */
public final class SecureBrowserSessionCredentialIssuer
        implements BrowserSessionCredentialIssuer {

    private static final int RANDOM_BYTES = 32;
    private final SecureRandom secureRandom;

    public SecureBrowserSessionCredentialIssuer(SecureRandom secureRandom) {
        this.secureRandom = Objects.requireNonNull(secureRandom, "secureRandom must not be null");
    }

    @Override
    public IssuedBrowserSessionCredential issue() {
        byte[] secret = new byte[RANDOM_BYTES];
        try {
            secureRandom.nextBytes(secret);
            String cookieValue = Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
            byte[] cookieHash = MessageDigest.getInstance("SHA-256").digest(secret);
            return new IssuedBrowserSessionCredential(cookieValue, cookieHash);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        } finally {
            java.util.Arrays.fill(secret, (byte) 0);
        }
    }
}
