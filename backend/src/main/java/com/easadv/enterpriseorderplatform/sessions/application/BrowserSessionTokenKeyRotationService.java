package com.easadv.enterpriseorderplatform.sessions.application;

import com.easadv.enterpriseorderplatform.sessions.application.contract.AccountSessionTokenKeyRotation;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRepository;
import com.easadv.enterpriseorderplatform.sessions.application.contract.TokenCipher;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.Arrays;
import java.util.Optional;

/** Re-encrypts persisted account tokens under the active key without contacting the OIDC provider. */
@Service
@ConditionalOnProperty(prefix = "app.bff", name = "enabled", havingValue = "true")
public class BrowserSessionTokenKeyRotationService {

    private static final String AAD_VERSION = "eop-bff-token-v1";

    private final BrowserSessionRepository repository;
    private final TokenCipher tokenCipher;

    public BrowserSessionTokenKeyRotationService(
            BrowserSessionRepository repository,
            TokenCipher tokenCipher
    ) {
        this.repository = repository;
        this.tokenCipher = tokenCipher;
    }

    @Transactional
    public boolean rotateNext(Instant now) {
        String activeKeyId = tokenCipher.activeKeyId();
        if (activeKeyId == null || activeKeyId.isBlank()) {
            throw new IllegalStateException("BFF active encryption key id is unavailable");
        }

        Optional<AccountSessionTokenKeyRotation> candidate =
                repository.findNextAccountForTokenKeyRotation(activeKeyId, now);
        if (candidate.isEmpty()) return false;

        AccountSessionTokenKeyRotation account = candidate.get();
        byte[] encryptedAccess = account.accessTokenCiphertext();
        byte[] encryptedRefresh = account.refreshTokenCiphertext();
        byte[] oldAccessAad = null;
        byte[] oldRefreshAad = null;
        byte[] newAccessAad = null;
        byte[] newRefreshAad = null;
        byte[] accessToken = null;
        byte[] refreshToken = null;
        byte[] rotatedAccess = null;
        byte[] rotatedRefresh = null;
        try {
            oldAccessAad = associatedData(account, account.encryptionKeyId(), "access");
            oldRefreshAad = associatedData(account, account.encryptionKeyId(), "refresh");
            accessToken = tokenCipher.decrypt(encryptedAccess, oldAccessAad);
            refreshToken = tokenCipher.decrypt(encryptedRefresh, oldRefreshAad);

            newAccessAad = associatedData(account, activeKeyId, "access");
            newRefreshAad = associatedData(account, activeKeyId, "refresh");
            rotatedAccess = tokenCipher.encrypt(accessToken, newAccessAad);
            rotatedRefresh = tokenCipher.encrypt(refreshToken, newRefreshAad);

            return repository.rotateAccountTokenCiphertexts(
                    account.accountSessionId(),
                    account.rowVersion(),
                    rotatedAccess,
                    rotatedRefresh,
                    activeKeyId,
                    now
            );
        } finally {
            clear(encryptedAccess);
            clear(encryptedRefresh);
            clear(oldAccessAad);
            clear(oldRefreshAad);
            clear(newAccessAad);
            clear(newRefreshAad);
            clear(accessToken);
            clear(refreshToken);
            clear(rotatedAccess);
            clear(rotatedRefresh);
        }
    }

    private static byte[] associatedData(
            AccountSessionTokenKeyRotation account, String keyId, String purpose
    ) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream data = new DataOutputStream(bytes)) {
                data.writeUTF(AAD_VERSION);
                data.writeUTF(account.browserSessionId().toString());
                data.writeUTF(account.accountSessionId().toString());
                data.writeUTF(account.issuer());
                data.writeUTF(account.subject());
                data.writeUTF(account.clientId());
                data.writeUTF(account.realm());
                data.writeUTF(keyId);
                data.writeUTF(purpose);
            }
            return bytes.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to create token key-rotation context", exception);
        }
    }

    private static void clear(byte[] value) {
        if (value != null) Arrays.fill(value, (byte) 0);
    }
}
