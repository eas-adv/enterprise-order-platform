package com.easadv.enterpriseorderplatform.sessions.application;

import com.easadv.enterpriseorderplatform.sessions.application.contract.AccountSessionCredentials;
import com.easadv.enterpriseorderplatform.sessions.application.contract.AccountSessionRecord;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionCredentialIssuer;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRecord;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionAccount;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionContext;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRepository;
import com.easadv.enterpriseorderplatform.sessions.application.contract.CreatedBrowserSession;
import com.easadv.enterpriseorderplatform.sessions.application.contract.IssuedBrowserSessionCredential;
import com.easadv.enterpriseorderplatform.sessions.application.contract.TokenCipher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Coordinates durable browser-session lifecycle operations.
 *
 * <p>Methods accepting account credentials must only be called after the OIDC
 * boundary has validated the issuer, subject, client, and token response. This
 * service never performs provider authentication or provider-side revocation.</p>
 */
@Service
@ConditionalOnProperty(prefix = "app.bff", name = "enabled", havingValue = "true")
@Transactional
public class BrowserSessionApplicationService {

    private static final String AAD_VERSION = "eop-bff-token-v1";

    private final BrowserSessionRepository repository;
    private final BrowserSessionCredentialIssuer credentialIssuer;
    private final TokenCipher tokenCipher;
    private final String encryptionKeyId;

    public BrowserSessionApplicationService(
            BrowserSessionRepository repository,
            BrowserSessionCredentialIssuer credentialIssuer,
            TokenCipher tokenCipher,
            @Value("${app.bff.token-encryption-key-id}") String encryptionKeyId
    ) {
        if (encryptionKeyId == null || encryptionKeyId.isBlank()) {
            throw new IllegalArgumentException("BFF token encryption key id is required");
        }
        this.repository = repository;
        this.credentialIssuer = credentialIssuer;
        this.tokenCipher = tokenCipher;
        this.encryptionKeyId = encryptionKeyId;
    }

    /**
     * Creates the browser session and its first authenticated account atomically.
     * The cookie value is returned only after both inserts and initial selection commit.
     */
    public CreatedBrowserSession create(
            AccountSessionCredentials credentials,
            Instant now,
            Duration lifetime
    ) {
        requireValidTime(now, credentials);
        if (lifetime == null || lifetime.isZero() || lifetime.isNegative()) {
            throw new IllegalArgumentException("Browser session lifetime must be positive");
        }

        UUID browserSessionId = UUID.randomUUID();
        UUID accountSessionId = UUID.randomUUID();
        IssuedBrowserSessionCredential issued = credentialIssuer.issue();

        BrowserSessionRecord browserSession = new BrowserSessionRecord(
                browserSessionId,
                issued.cookieHash(),
                null,
                0,
                now,
                now,
                now.plus(lifetime),
                null
        );
        AccountSessionRecord accountSession = encryptCredentials(
                browserSessionId, accountSessionId, credentials, now
        );

        repository.create(browserSession);
        if (!repository.addAccount(accountSession, now)) {
            throw new IllegalStateException("Initial account could not be attached to the browser session");
        }
        if (!repository.selectActiveAccount(browserSessionId, accountSessionId, 0, now)) {
            throw new IllegalStateException("Initial browser account selection failed");
        }

        return new CreatedBrowserSession(
                browserSessionId, accountSessionId, issued.cookieValue(), 1
        );
    }

    /** Resolves only a currently valid browser session from a SHA-256 cookie digest. */
    public Optional<BrowserSessionRecord> findActiveBrowserSession(
            byte[] cookieHash,
            Instant now
    ) {
        if (cookieHash == null || cookieHash.length != 32 || now == null) {
            throw new IllegalArgumentException("A SHA-256 browser cookie hash and time are required");
        }
        return repository.findActiveByCookieHash(cookieHash, now);
    }

    /** Returns the authoritative browser context and safe account metadata. */
    public Optional<BrowserSessionContext> getContext(byte[] cookieHash, Instant now) {
        if (cookieHash == null || cookieHash.length != 32 || now == null) {
            throw new IllegalArgumentException("A SHA-256 browser cookie hash and time are required");
        }
        Optional<BrowserSessionRecord> browserSession = repository.findActiveByCookieHash(cookieHash, now);
        if (browserSession.isEmpty()) {
            return Optional.empty();
        }
        BrowserSessionRecord session = browserSession.orElseThrow();
        List<BrowserSessionAccount> accounts = repository.findAccounts(
                session.id(), session.activeAccountId(), now);
        return Optional.of(new BrowserSessionContext(
                session.id(), session.activeAccountId(), session.contextVersion(),
                session.expiresAt(), accounts));
    }

    /** Adds a separately authenticated identity to the active browser session. */
    public UUID addAccount(
            byte[] cookieHash,
            AccountSessionCredentials credentials,
            Instant now
    ) {
        if (cookieHash == null || cookieHash.length != 32) {
            throw new IllegalArgumentException("A SHA-256 browser cookie hash is required");
        }
        requireValidTime(now, credentials);
        BrowserSessionRecord browserSession = repository.findActiveByCookieHash(cookieHash, now)
                .orElseThrow(() -> new IllegalStateException("Active browser session not found"));

        UUID accountSessionId = UUID.randomUUID();
        boolean added = repository.addAccount(encryptCredentials(
                browserSession.id(), accountSessionId, credentials, now
        ), now);
        if (!added) {
            throw new IllegalStateException("Account could not be attached to the active browser session");
        }
        return accountSessionId;
    }

    /** Returns false when the cookie is unknown/expired or the context version is stale. */
    public boolean selectActiveAccount(
            byte[] cookieHash,
            UUID accountSessionId,
            long expectedContextVersion,
            Instant now
    ) {
        if (cookieHash == null || cookieHash.length != 32 || now == null) {
            throw new IllegalArgumentException("A SHA-256 browser cookie hash and time are required");
        }
        BrowserSessionRecord browserSession = repository.findActiveByCookieHash(cookieHash, now)
                .orElse(null);
        return browserSession != null && repository.selectActiveAccount(
                browserSession.id(), accountSessionId, expectedContextVersion, now
        );
    }

    /**
     * Revokes only the local BFF browser-session record. This does not prove or
     * perform revocation of any identity-provider session or offline token.
     */
    public boolean revokeLocalBrowserSession(byte[] cookieHash, Instant now) {
        if (cookieHash == null || cookieHash.length != 32 || now == null) {
            throw new IllegalArgumentException("A SHA-256 browser cookie hash and time are required");
        }
        BrowserSessionRecord browserSession = repository.findActiveByCookieHash(cookieHash, now)
                .orElse(null);
        return browserSession != null && repository.revoke(browserSession.id(), now);
    }

    private AccountSessionRecord encryptCredentials(
            UUID browserSessionId,
            UUID accountSessionId,
            AccountSessionCredentials credentials,
            Instant now
    ) {
        byte[] accessToken = credentials.accessToken();
        byte[] refreshToken = credentials.refreshToken();
        byte[] encryptedAccess = null;
        byte[] encryptedRefresh = null;
        try {
            encryptedAccess = tokenCipher.encrypt(
                    accessToken, associatedData(browserSessionId, accountSessionId, credentials, encryptionKeyId, "access")
            );
            encryptedRefresh = tokenCipher.encrypt(
                    refreshToken, associatedData(browserSessionId, accountSessionId, credentials, encryptionKeyId, "refresh")
            );
            return new AccountSessionRecord(
                    accountSessionId,
                    browserSessionId,
                    credentials.issuer(),
                    credentials.subject(),
                    credentials.clientId(),
                    credentials.realm(),
                    encryptedAccess,
                    encryptedRefresh,
                    encryptionKeyId,
                    credentials.accessTokenExpiresAt(),
                    credentials.refreshTokenExpiresAt(),
                    now,
                    now
            );
        } finally {
            Arrays.fill(accessToken, (byte) 0);
            Arrays.fill(refreshToken, (byte) 0);
            if (encryptedAccess != null) {
                Arrays.fill(encryptedAccess, (byte) 0);
            }
            if (encryptedRefresh != null) {
                Arrays.fill(encryptedRefresh, (byte) 0);
            }
        }
    }

    private static byte[] associatedData(
            UUID browserSessionId,
            UUID accountSessionId,
            AccountSessionCredentials credentials,
            String encryptionKeyId,
            String tokenPurpose
    ) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream data = new DataOutputStream(bytes)) {
                data.writeUTF(AAD_VERSION);
                data.writeUTF(browserSessionId.toString());
                data.writeUTF(accountSessionId.toString());
                data.writeUTF(credentials.issuer());
                data.writeUTF(credentials.subject());
                data.writeUTF(credentials.clientId());
                data.writeUTF(credentials.realm());
                data.writeUTF(encryptionKeyId);
                data.writeUTF(tokenPurpose);
            }
            return bytes.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to create token encryption context", exception);
        }
    }

    private static void requireValidTime(Instant now, AccountSessionCredentials credentials) {
        if (now == null || credentials == null
                || !credentials.accessTokenExpiresAt().isAfter(now)
                || (credentials.refreshTokenExpiresAt() != null
                    && !credentials.refreshTokenExpiresAt().isAfter(now))) {
            throw new IllegalArgumentException("Authenticated account credentials are expired or invalid");
        }
    }
}