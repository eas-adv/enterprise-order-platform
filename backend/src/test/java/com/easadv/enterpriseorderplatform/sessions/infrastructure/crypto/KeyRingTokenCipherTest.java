package com.easadv.enterpriseorderplatform.sessions.infrastructure.crypto;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class KeyRingTokenCipherTest {

    @Test
    void decryptsExistingCiphertextAfterTheActiveKeyRotates() {
        byte[] oldKey = new byte[32];
        byte[] newKey = new byte[32];
        Arrays.fill(oldKey, (byte) 0x11);
        Arrays.fill(newKey, (byte) 0x22);
        byte[] plaintext = "opaque-provider-token".getBytes(StandardCharsets.UTF_8);
        byte[] associatedData = "account-context:key-v1".getBytes(StandardCharsets.UTF_8);

        KeyRingTokenCipher beforeRotation = new KeyRingTokenCipher(
                Map.of("key-v1", oldKey), "key-v1", new SecureRandom());
        byte[] oldCiphertext = beforeRotation.encrypt(plaintext, associatedData);

        KeyRingTokenCipher afterRotation = new KeyRingTokenCipher(
                Map.of("key-v1", oldKey, "key-v2", newKey), "key-v2", new SecureRandom());
        byte[] recovered = afterRotation.decrypt(oldCiphertext, associatedData);
        byte[] newCiphertext = afterRotation.encrypt(plaintext, associatedData);

        assertThat(afterRotation.activeKeyId()).isEqualTo("key-v2");
        assertThat(recovered).containsExactly(plaintext);
        assertThat(afterRotation.decrypt(newCiphertext, associatedData)).containsExactly(plaintext);
        assertThat(newCiphertext).isNotEqualTo(oldCiphertext);
    }

    @Test
    void failsClosedWhenCiphertextReferencesAKeyThatIsNoLongerConfigured() {
        byte[] key = new byte[32];
        byte[] ciphertext = new KeyRingTokenCipher(
                Map.of("retired-key", key), "retired-key", new SecureRandom())
                .encrypt(new byte[] { 1, 2, 3 }, new byte[] { 4, 5, 6 });
        KeyRingTokenCipher withoutRetiredKey = new KeyRingTokenCipher(
                Map.of("active-key", new byte[32]), "active-key", new SecureRandom());

        assertThatThrownBy(() -> withoutRetiredKey.decrypt(ciphertext, new byte[] { 4, 5, 6 }))
                .isInstanceOf(TokenCipherException.class);
    }

    @Test
    void authenticatesTheAssociatedDataAndRejectsModifiedEnvelope() {
        KeyRingTokenCipher cipher = new KeyRingTokenCipher(
                Map.of("key-v1", new byte[32]), "key-v1", new SecureRandom());
        byte[] ciphertext = cipher.encrypt(new byte[] { 9, 8, 7 }, new byte[] { 1, 2, 3 });

        assertThatThrownBy(() -> cipher.decrypt(ciphertext, new byte[] { 1, 2, 4 }))
                .isInstanceOf(TokenCipherException.class);

        byte[] modified = ciphertext.clone();
        modified[2] = (byte) 'x';
        assertThatThrownBy(() -> cipher.decrypt(modified, new byte[] { 1, 2, 3 }))
                .isInstanceOf(TokenCipherException.class);
    }

    @Test
    void rejectsInvalidKeyIdsAndNonAes256KeyMaterial() {
        assertThatThrownBy(() -> new KeyRingTokenCipher(
                Map.of("bad key id", new byte[32]), "bad key id", new SecureRandom()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new KeyRingTokenCipher(
                Map.of("key-v1", new byte[16]), "key-v1", new SecureRandom()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
