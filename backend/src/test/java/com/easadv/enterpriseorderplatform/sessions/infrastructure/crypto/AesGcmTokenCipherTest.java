package com.easadv.enterpriseorderplatform.sessions.infrastructure.crypto;

import com.easadv.enterpriseorderplatform.sessions.application.contract.TokenCipher;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AesGcmTokenCipherTest {

    private static final byte[] KEY = new byte[32];
    private static final byte[] CONTEXT = "issuer|subject|account-id".getBytes(StandardCharsets.UTF_8);
    private static final byte[] TOKEN = "opaque-test-token-value".getBytes(StandardCharsets.UTF_8);

    private final TokenCipher cipher = new AesGcmTokenCipher(KEY, new SecureRandom());

    @Test
    void encryptsAndDecryptsTokenWithTheSameAuthenticatedContext() {
        byte[] encrypted = cipher.encrypt(TOKEN, CONTEXT);

        assertArrayEquals(TOKEN, cipher.decrypt(encrypted, CONTEXT));
    }

    @Test
    void usesANewNonceForEveryEncryptionOfTheSameToken() {
        byte[] first = cipher.encrypt(TOKEN, CONTEXT);
        byte[] second = cipher.encrypt(TOKEN, CONTEXT);

        assertNotEquals(Arrays.toString(first), Arrays.toString(second));
        assertTrue(first.length >= 29);
        assertTrue(second.length >= 29);
    }

    @Test
    void rejectsDecryptionWhenAuthenticatedContextChanges() {
        byte[] encrypted = cipher.encrypt(TOKEN, CONTEXT);
        byte[] differentContext = "different-issuer|subject|account-id"
                .getBytes(StandardCharsets.UTF_8);

        assertThrows(TokenCipherException.class,
                () -> cipher.decrypt(encrypted, differentContext));
    }

    @Test
    void rejectsTamperedCiphertext() {
        byte[] encrypted = cipher.encrypt(TOKEN, CONTEXT);
        encrypted[encrypted.length - 1] ^= 0x01;

        assertThrows(TokenCipherException.class,
                () -> cipher.decrypt(encrypted, CONTEXT));
    }

    @Test
    void rejectsUnsupportedOrTruncatedEnvelope() {
        assertThrows(TokenCipherException.class,
                () -> cipher.decrypt(new byte[]{1, 2, 3}, CONTEXT));

        byte[] unsupportedVersion = new byte[29];
        unsupportedVersion[0] = 2;
        assertThrows(TokenCipherException.class,
                () -> cipher.decrypt(unsupportedVersion, CONTEXT));
    }

    @Test
    void rejectsInvalidKeyLength() {
        assertThrows(IllegalArgumentException.class,
                () -> new AesGcmTokenCipher(new byte[16], new SecureRandom()));
    }

    @Test
    void rejectsEmptyPlaintext() {
        assertThrows(IllegalArgumentException.class,
                () -> cipher.encrypt(new byte[0], CONTEXT));
    }
}
