package com.easadv.enterpriseorderplatform.sessions.infrastructure.crypto;

/**
 * Indicates token encryption or authenticated decryption failure.
 */
public final class TokenCipherException extends RuntimeException {

    public TokenCipherException(String message) {
        super(message);
    }

    public TokenCipherException(String message, Throwable cause) {
        super(message, cause);
    }
}
