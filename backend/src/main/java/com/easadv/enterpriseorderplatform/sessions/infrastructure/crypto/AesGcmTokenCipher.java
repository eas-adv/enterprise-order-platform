package com.easadv.enterpriseorderplatform.sessions.infrastructure.crypto;

import com.easadv.enterpriseorderplatform.sessions.application.contract.TokenCipher;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Objects;

/**
 * AES-256-GCM token encryption with a fresh 96-bit nonce for every encryption.
 *
 * <p>Envelope format: one format-version byte, the 12-byte nonce, then the
 * authenticated ciphertext (including the 128-bit GCM tag).</p>
 *
 * <p>The key must be supplied by external secret management. This class does
 * not load, persist, rotate, or log key material.</p>
 */
public final class AesGcmTokenCipher implements TokenCipher {

    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int KEY_LENGTH_BYTES = 32;
    private static final int NONCE_LENGTH_BYTES = 12;
    private static final int TAG_LENGTH_BITS = 128;
    private static final int TAG_LENGTH_BYTES = TAG_LENGTH_BITS / Byte.SIZE;
    private static final byte FORMAT_VERSION = 1;
    private static final int ENVELOPE_HEADER_LENGTH = 1 + NONCE_LENGTH_BYTES;
    private static final int MIN_ENVELOPE_LENGTH = ENVELOPE_HEADER_LENGTH + TAG_LENGTH_BYTES;

    private final SecretKeySpec key;
    private final SecureRandom secureRandom;

    public AesGcmTokenCipher(byte[] key, SecureRandom secureRandom) {
        Objects.requireNonNull(key, "key must not be null");
        if (key.length != KEY_LENGTH_BYTES) {
            throw new IllegalArgumentException("AES-256 key must contain exactly 32 bytes");
        }
        this.key = new SecretKeySpec(key.clone(), "AES");
        this.secureRandom = Objects.requireNonNull(secureRandom, "secureRandom must not be null");
    }

    @Override
    public byte[] encrypt(byte[] plaintext, byte[] associatedData) {
        Objects.requireNonNull(plaintext, "plaintext must not be null");
        Objects.requireNonNull(associatedData, "associatedData must not be null");
        if (plaintext.length == 0) {
            throw new IllegalArgumentException("plaintext must not be empty");
        }

        byte[] nonce = new byte[NONCE_LENGTH_BYTES];
        secureRandom.nextBytes(nonce);

        try {
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH_BITS, nonce));
            cipher.updateAAD(associatedData);
            byte[] ciphertext = cipher.doFinal(plaintext);

            byte[] envelope = new byte[ENVELOPE_HEADER_LENGTH + ciphertext.length];
            envelope[0] = FORMAT_VERSION;
            System.arraycopy(nonce, 0, envelope, 1, nonce.length);
            System.arraycopy(ciphertext, 0, envelope, ENVELOPE_HEADER_LENGTH, ciphertext.length);
            return envelope;
        } catch (GeneralSecurityException exception) {
            throw new TokenCipherException("Token encryption failed", exception);
        } finally {
            Arrays.fill(nonce, (byte) 0);
        }
    }

    @Override
    public byte[] decrypt(byte[] encrypted, byte[] associatedData) {
        Objects.requireNonNull(encrypted, "encrypted must not be null");
        Objects.requireNonNull(associatedData, "associatedData must not be null");
        if (encrypted.length < MIN_ENVELOPE_LENGTH || encrypted[0] != FORMAT_VERSION) {
            throw new TokenCipherException("Encrypted token envelope is invalid");
        }

        byte[] nonce = Arrays.copyOfRange(encrypted, 1, ENVELOPE_HEADER_LENGTH);
        byte[] ciphertext = Arrays.copyOfRange(
                encrypted, ENVELOPE_HEADER_LENGTH, encrypted.length
        );

        try {
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH_BITS, nonce));
            cipher.updateAAD(associatedData);
            return cipher.doFinal(ciphertext);
        } catch (AEADBadTagException exception) {
            throw new TokenCipherException("Encrypted token authentication failed", exception);
        } catch (GeneralSecurityException exception) {
            throw new TokenCipherException("Token decryption failed", exception);
        } finally {
            Arrays.fill(nonce, (byte) 0);
            Arrays.fill(ciphertext, (byte) 0);
        }
    }
}
