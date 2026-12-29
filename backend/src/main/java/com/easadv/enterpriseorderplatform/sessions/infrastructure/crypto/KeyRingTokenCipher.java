package com.easadv.enterpriseorderplatform.sessions.infrastructure.crypto;

import com.easadv.enterpriseorderplatform.sessions.application.contract.TokenCipher;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Versioned AES-GCM key ring. Ciphertext envelopes identify the key required for
 * decryption, while all new ciphertext uses the configured active key.
 *
 * <p>Old keys must remain configured until the rotation worker has re-encrypted
 * every durable account token and all short-lived OIDC transactions have expired.</p>
 */
public final class KeyRingTokenCipher implements TokenCipher {

    private static final byte[] MAGIC = new byte[] { 'E', 'O', 'P', 'K' };
    private static final byte ENVELOPE_VERSION = 1;
    private static final int HEADER_BYTES = 6;
    private static final int MAX_KEY_ID_BYTES = 100;
    private static final int MIN_AES_GCM_ENVELOPE_BYTES = 29;
    private static final Pattern KEY_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,99}");

    private final Map<String, AesGcmTokenCipher> ciphers;
    private final String activeKeyId;

    public KeyRingTokenCipher(
            Map<String, byte[]> keyMaterial,
            String activeKeyId,
            SecureRandom secureRandom
    ) {
        Objects.requireNonNull(keyMaterial, "keyMaterial must not be null");
        Objects.requireNonNull(secureRandom, "secureRandom must not be null");
        if (keyMaterial.isEmpty() || keyMaterial.size() > 10
                || activeKeyId == null || !KEY_ID.matcher(activeKeyId).matches()
                || !keyMaterial.containsKey(activeKeyId)) {
            throw new IllegalArgumentException("BFF encryption key ring or active key id is invalid");
        }

        Map<String, AesGcmTokenCipher> configured = new HashMap<>();
        keyMaterial.forEach((keyId, key) -> {
            if (keyId == null || !KEY_ID.matcher(keyId).matches() || key == null || key.length != 32) {
                throw new IllegalArgumentException("BFF encryption key ring contains an invalid entry");
            }
            configured.put(keyId, new AesGcmTokenCipher(key, secureRandom));
        });
        this.ciphers = Map.copyOf(configured);
        this.activeKeyId = activeKeyId;
    }

    @Override
    public byte[] encrypt(byte[] plaintext, byte[] associatedData) {
        byte[] keyIdBytes = activeKeyId.getBytes(StandardCharsets.UTF_8);
        byte[] encrypted = null;
        try {
            encrypted = ciphers.get(activeKeyId).encrypt(plaintext, associatedData);
            ByteBuffer envelope = ByteBuffer.allocate(HEADER_BYTES + keyIdBytes.length + encrypted.length);
            envelope.put(MAGIC);
            envelope.put(ENVELOPE_VERSION);
            envelope.put((byte) keyIdBytes.length);
            envelope.put(keyIdBytes);
            envelope.put(encrypted);
            return envelope.array();
        } finally {
            Arrays.fill(keyIdBytes, (byte) 0);
            if (encrypted != null) Arrays.fill(encrypted, (byte) 0);
        }
    }

    @Override
    public byte[] decrypt(byte[] encrypted, byte[] associatedData) {
        Objects.requireNonNull(encrypted, "encrypted must not be null");
        Objects.requireNonNull(associatedData, "associatedData must not be null");
        if (encrypted.length < HEADER_BYTES + 1 + MIN_AES_GCM_ENVELOPE_BYTES
                || !hasMagic(encrypted)
                || encrypted[4] != ENVELOPE_VERSION) {
            throw new TokenCipherException("Encrypted key-ring envelope is invalid");
        }

        int keyIdLength = Byte.toUnsignedInt(encrypted[5]);
        if (keyIdLength < 1 || keyIdLength > MAX_KEY_ID_BYTES
                || encrypted.length < HEADER_BYTES + keyIdLength + MIN_AES_GCM_ENVELOPE_BYTES) {
            throw new TokenCipherException("Encrypted key-ring envelope is invalid");
        }

        byte[] keyIdBytes = Arrays.copyOfRange(encrypted, HEADER_BYTES, HEADER_BYTES + keyIdLength);
        byte[] innerCiphertext = Arrays.copyOfRange(encrypted, HEADER_BYTES + keyIdLength, encrypted.length);
        try {
            String keyId = new String(keyIdBytes, StandardCharsets.UTF_8);
            if (!KEY_ID.matcher(keyId).matches()
                    || !Arrays.equals(keyId.getBytes(StandardCharsets.UTF_8), keyIdBytes)) {
                throw new TokenCipherException("Encrypted key-ring identifier is invalid");
            }
            AesGcmTokenCipher cipher = ciphers.get(keyId);
            if (cipher == null) {
                throw new TokenCipherException("Required BFF encryption key is unavailable");
            }
            return cipher.decrypt(innerCiphertext, associatedData);
        } finally {
            Arrays.fill(keyIdBytes, (byte) 0);
            Arrays.fill(innerCiphertext, (byte) 0);
        }
    }

    @Override
    public String activeKeyId() {
        return activeKeyId;
    }

    private static boolean hasMagic(byte[] encrypted) {
        for (int index = 0; index < MAGIC.length; index++) {
            if (encrypted[index] != MAGIC[index]) return false;
        }
        return true;
    }
}
