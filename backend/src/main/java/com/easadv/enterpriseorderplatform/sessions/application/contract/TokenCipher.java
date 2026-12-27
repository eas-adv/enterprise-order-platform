package com.easadv.enterpriseorderplatform.sessions.application.contract;

/**
 * Encrypts and decrypts sensitive token material using caller-supplied authenticated context.
 */
public interface TokenCipher {

    byte[] encrypt(byte[] plaintext, byte[] associatedData);

    byte[] decrypt(byte[] encrypted, byte[] associatedData);
}
