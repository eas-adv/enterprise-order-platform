package com.easadv.enterpriseorderplatform.sessions.application;

import com.easadv.enterpriseorderplatform.sessions.application.contract.AccountSessionTokenKeyRotation;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRepository;
import com.easadv.enterpriseorderplatform.sessions.infrastructure.crypto.KeyRingTokenCipher;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BrowserSessionTokenKeyRotationServiceTest {

    private static final String AAD_VERSION = "eop-bff-token-v1";

    @Test
    void reencryptsBothTokensAndPersistsTheNewActiveKeyId() throws Exception {
        byte[] oldKey = new byte[32];
        byte[] newKey = new byte[32];
        java.util.Arrays.fill(oldKey, (byte) 0x31);
        java.util.Arrays.fill(newKey, (byte) 0x42);
        KeyRingTokenCipher keyRing = new KeyRingTokenCipher(
                Map.of("key-v1", oldKey, "key-v2", newKey), "key-v2", new java.security.SecureRandom());

        UUID accountId = UUID.randomUUID();
        UUID browserId = UUID.randomUUID();
        String issuer = "https://identity.example/realms/staff";
        String subject = "provider-subject";
        String clientId = "staff-bff";
        String realm = "enterprise-order-platform";
        byte[] accessToken = "access-token".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] refreshToken = "refresh-token".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] oldAccess = keyRingForOldKey(oldKey).encrypt(
                accessToken, aad(browserId, accountId, issuer, subject, clientId, realm, "key-v1", "access"));
        byte[] oldRefresh = keyRingForOldKey(oldKey).encrypt(
                refreshToken, aad(browserId, accountId, issuer, subject, clientId, realm, "key-v1", "refresh"));
        AccountSessionTokenKeyRotation candidate = new AccountSessionTokenKeyRotation(
                accountId, browserId, issuer, subject, clientId, realm,
                oldAccess, oldRefresh, "key-v1",
                Instant.parse("2026-12-28T13:00:00Z"),
                Instant.parse("2026-12-28T20:00:00Z"),
                7);

        BrowserSessionRepository repository = mock(BrowserSessionRepository.class);
        when(repository.findNextAccountForTokenKeyRotation(eq("key-v2"), any(Instant.class)))
                .thenReturn(Optional.of(candidate));
        AtomicReference<byte[]> persistedAccess = new AtomicReference<>();
        AtomicReference<byte[]> persistedRefresh = new AtomicReference<>();
        when(repository.rotateAccountTokenCiphertexts(
                eq(accountId), eq(7L), any(byte[].class), any(byte[].class),
                eq("key-v2"), any(Instant.class))).thenAnswer(invocation -> {
                    persistedAccess.set(((byte[]) invocation.getArgument(2)).clone());
                    persistedRefresh.set(((byte[]) invocation.getArgument(3)).clone());
                    return true;
                });

        BrowserSessionTokenKeyRotationService service =
                new BrowserSessionTokenKeyRotationService(repository, keyRing);
        Instant now = Instant.parse("2026-12-28T12:30:00Z");

        assertThat(service.rotateNext(now)).isTrue();

        verify(repository).rotateAccountTokenCiphertexts(
                eq(accountId), eq(7L), any(byte[].class), any(byte[].class),
                eq("key-v2"), eq(now));
        assertThat(keyRing.decrypt(persistedAccess.get(),
                aad(browserId, accountId, issuer, subject, clientId, realm, "key-v2", "access")))
                .containsExactly(accessToken);
        assertThat(keyRing.decrypt(persistedRefresh.get(),
                aad(browserId, accountId, issuer, subject, clientId, realm, "key-v2", "refresh")))
                .containsExactly(refreshToken);
    }

    @Test
    void returnsFalseWhenNoLiveAccountUsesARetiredKey() {
        BrowserSessionRepository repository = mock(BrowserSessionRepository.class);
        KeyRingTokenCipher keyRing = new KeyRingTokenCipher(
                Map.of("key-v2", new byte[32]), "key-v2", new java.security.SecureRandom());
        when(repository.findNextAccountForTokenKeyRotation(eq("key-v2"), any(Instant.class)))
                .thenReturn(Optional.empty());

        assertThat(new BrowserSessionTokenKeyRotationService(repository, keyRing)
                .rotateNext(Instant.parse("2026-12-28T12:30:00Z"))).isFalse();
        verify(repository, never()).rotateAccountTokenCiphertexts(
                any(), anyLong(), any(), any(), anyString(), any());
    }

    private static KeyRingTokenCipher keyRingForOldKey(byte[] oldKey) {
        return new KeyRingTokenCipher(
                Map.of("key-v1", oldKey), "key-v1", new java.security.SecureRandom());
    }

    private static byte[] aad(
            UUID browserId, UUID accountId, String issuer, String subject,
            String clientId, String realm, String keyId, String purpose
    ) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream data = new DataOutputStream(bytes)) {
            data.writeUTF(AAD_VERSION);
            data.writeUTF(browserId.toString());
            data.writeUTF(accountId.toString());
            data.writeUTF(issuer);
            data.writeUTF(subject);
            data.writeUTF(clientId);
            data.writeUTF(realm);
            data.writeUTF(keyId);
            data.writeUTF(purpose);
        }
        return bytes.toByteArray();
    }
}
