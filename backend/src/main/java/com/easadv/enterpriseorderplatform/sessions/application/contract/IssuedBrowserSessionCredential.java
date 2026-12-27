package com.easadv.enterpriseorderplatform.sessions.application.contract;

import java.util.Objects;

/**
 * Newly issued browser credential. The raw value is returned only to the HTTP boundary;
 * persistence must use the one-way hash.
 */
public final class IssuedBrowserSessionCredential {

    private final String cookieValue;
    private final byte[] cookieHash;

    public IssuedBrowserSessionCredential(String cookieValue, byte[] cookieHash) {
        this.cookieValue = Objects.requireNonNull(cookieValue, "cookieValue must not be null");
        Objects.requireNonNull(cookieHash, "cookieHash must not be null");
        if (cookieValue.isBlank() || cookieHash.length != 32) {
            throw new IllegalArgumentException("Browser session credential is invalid");
        }
        this.cookieHash = cookieHash.clone();
    }

    public String cookieValue() {
        return cookieValue;
    }

    public byte[] cookieHash() {
        return cookieHash.clone();
    }

    @Override
    public String toString() {
        return "IssuedBrowserSessionCredential[cookieValue=<redacted>, cookieHash=<redacted>]";
    }
}
