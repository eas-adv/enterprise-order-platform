package com.easadv.enterpriseorderplatform.sessions.application;

import com.easadv.enterpriseorderplatform.sessions.application.contract.ActiveAccountTokenContext;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionCredentialIssuer;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRepository;
import com.easadv.enterpriseorderplatform.sessions.application.contract.TokenCipher;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BrowserSessionAccessTokenResolutionTest {

    @Test
    void decryptsOnlyTheActiveAccountTokenWithThePersistedAssociatedData() throws Exception {
        BrowserSessionRepository repository = mock(BrowserSessionRepository.class);
        BrowserSessionCredentialIssuer credentialIssuer = mock(BrowserSessionCredentialIssuer.class);
        TokenCipher cipher = mock(TokenCipher.class);
        BrowserSessionApplicationService service =
                new BrowserSessionApplicationService(repository, credentialIssuer, cipher, "key-v1");

        UUID browserId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        Instant expiry = Instant.parse("2026-12-28T13:00:00Z");
        byte[] ciphertext = new byte[] { 1, 2, 3, 4 };
        ActiveAccountTokenContext context = new ActiveAccountTokenContext(
                browserId, accountId, 9,
                "https://identity.example/realms/customers", "subject-1",
                "eop-bff-customer", "customers", ciphertext, "key-v1", expiry);
        when(repository.findActiveAccessTokenContext(any(byte[].class), eq(9L), any(Instant.class)))
                .thenReturn(Optional.of(context));
        AtomicReference<byte[]> capturedCiphertext = new AtomicReference<>();
        AtomicReference<byte[]> capturedAssociatedData = new AtomicReference<>();
        when(cipher.decrypt(any(byte[].class), any(byte[].class))).thenAnswer(invocation -> {
            capturedCiphertext.set(invocation.getArgument(0, byte[].class).clone());
            capturedAssociatedData.set(invocation.getArgument(1, byte[].class).clone());
            return "opaque-access-token".getBytes(StandardCharsets.UTF_8);
        });

        Optional<String> token = service.resolveActiveAccessToken(
                new byte[32], 9, Instant.parse("2026-12-28T12:00:00Z"));

        assertEquals(Optional.of("opaque-access-token"), token);
        byte[] expectedAad = expectedAssociatedData(
                browserId, accountId, context.issuer(), context.subject(), context.clientId(),
                context.realm(), "key-v1", "access");
        verify(cipher).decrypt(any(byte[].class), any(byte[].class));
        assertEquals(true, Arrays.equals(ciphertext, capturedCiphertext.get()));
        assertEquals(true, Arrays.equals(expectedAad, capturedAssociatedData.get()));
    }

    private static byte[] expectedAssociatedData(
            UUID browserId, UUID accountId, String issuer, String subject,
            String clientId, String realm, String keyId, String purpose
    ) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream data = new DataOutputStream(bytes)) {
            data.writeUTF("eop-bff-token-v1");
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
