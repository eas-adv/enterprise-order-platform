package com.easadv.enterpriseorderplatform.sessions.application;

import com.easadv.enterpriseorderplatform.sessions.application.contract.AccountSessionCredentials;
import com.easadv.enterpriseorderplatform.sessions.application.contract.ActiveAccountTokenContext;
import com.easadv.enterpriseorderplatform.sessions.application.contract.AccountSessionRecord;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionCredentialIssuer;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRecord;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionAccount;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionAccountIdentity;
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
import java.nio.charset.StandardCharsets;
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
            @Value("${EOP_BFF_TOKEN_ENCRYPTION_ACTIVE_KEY_ID}") String encryptionKeyId
    ) {
        if (encryptionKeyId == null || encryptionKeyId.isBlank()) {
            throw new IllegalArgumentException("BFF token encryption key id is required");
        }
        String cipherActiveKeyId = tokenCipher.activeKeyId();
        if (cipherActiveKeyId != null && !cipherActiveKeyId.equals(encryptionKeyId)) {
            throw new IllegalStateException("BFF active encryption key id does not match the configured key ring");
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

    /**
     * Decrypts the access token only for the cookie-bound, globally selected account
     * and the exact context version supplied by the browser. The token is returned
     * only to the server-side API authentication filter; it is never serialized to HTTP.
     */
    public Optional<String> resolveActiveAccessToken(
            byte[] cookieHash, long expectedContextVersion, Instant now
    ) {
        if (cookieHash == null || cookieHash.length != 32
                || expectedContextVersion < 1 || now == null) {
            throw new IllegalArgumentException("Cookie hash, context version and current time are required");
        }
        Optional<ActiveAccountTokenContext> resolved = repository.findActiveAccessTokenContext(
                cookieHash, expectedContextVersion, now);
        if (resolved.isEmpty()) {
            return Optional.empty();
        }

        ActiveAccountTokenContext context = resolved.orElseThrow();
        byte[] ciphertext = context.accessTokenCiphertext();
        byte[] aad = associatedData(
                context.browserSessionId(), context.accountSessionId(), context.issuer(),
                context.subject(), context.clientId(), context.realm(),
                context.encryptionKeyId(), "access");
        byte[] plaintext = null;
        try {
            plaintext = tokenCipher.decrypt(ciphertext, aad);
            String accessToken = new String(plaintext, StandardCharsets.UTF_8);
            return accessToken.isBlank() ? Optional.empty() : Optional.of(accessToken);
        } finally {
            Arrays.fill(ciphertext, (byte) 0);
            Arrays.fill(aad, (byte) 0);
            if (plaintext != null) {
                Arrays.fill(plaintext, (byte) 0);
            }
        }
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
        Optional<BrowserSessionRecord> browserSession = repository.findForAccountEnrollment(cookieHash, now);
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

    /** Resolves a valid browser session for a separately authenticated account enrollment. */
    public Optional<BrowserSessionRecord> findBrowserSessionForEnrollment(byte[] cookieHash, Instant now) {
        if (cookieHash == null || cookieHash.length != 32 || now == null) {
            throw new IllegalArgumentException("A SHA-256 browser cookie hash and time are required");
        }
        return repository.findForAccountEnrollment(cookieHash, now);
    }

    /** Adds or refreshes an explicitly authenticated identity without creating duplicate principals. */
    public UUID addAccount(
            byte[] cookieHash,
            AccountSessionCredentials credentials,
            Instant now
    ) {
        if (cookieHash == null || cookieHash.length != 32) {
            throw new IllegalArgumentException("A SHA-256 browser cookie hash is required");
        }
        requireValidTime(now, credentials);
        BrowserSessionRecord browserSession = repository.findForAccountEnrollment(cookieHash, now)
                .orElseThrow(() -> new IllegalStateException("Active browser session not found"));

        Optional<BrowserSessionAccountIdentity> existing = repository.findAccountByPrincipal(
                browserSession.id(), credentials.issuer(), credentials.subject());
        if (existing.isPresent()) {
            return replaceExistingAccount(browserSession, existing.orElseThrow(), credentials, now);
        }

        UUID accountSessionId = UUID.randomUUID();
        AccountSessionRecord account = encryptCredentials(
                browserSession.id(), accountSessionId, credentials, now);
        if (repository.addAccount(account, now)) {
            return accountSessionId;
        }
        Optional<BrowserSessionAccountIdentity> raced = repository.findAccountByPrincipal(
                browserSession.id(), credentials.issuer(), credentials.subject());
        if (raced.isPresent()) {
            return replaceExistingAccount(browserSession, raced.orElseThrow(), credentials, now);
        }
        throw new IllegalStateException("Account could not be attached to the active browser session");
    }

    private UUID replaceExistingAccount(
            BrowserSessionRecord browserSession,
            BrowserSessionAccountIdentity existing,
            AccountSessionCredentials credentials,
            Instant now
    ) {
        if ("REVOKED".equals(existing.status())) {
            throw new IllegalStateException("A revoked account cannot be re-enrolled before provider revocation completes");
        }
        AccountSessionRecord replacement = encryptCredentials(
                browserSession.id(), existing.accountId(), credentials, now);
        if (!repository.replaceAccountCredentials(replacement, existing.rowVersion(), now)) {
            throw new IllegalStateException("Existing account changed or is currently refreshing; retry enrollment");
        }
        return existing.accountId();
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
        BrowserSessionRecord browserSession = repository.findForAccountEnrollment(cookieHash, now)
                .orElse(null);
        return browserSession != null && repository.selectActiveAccount(
                browserSession.id(), accountSessionId, expectedContextVersion, now
        );
    }

    /**
     * Immediately revokes the local browser session and queues all associated provider
     * sessions for targeted asynchronous cleanup. Provider completion is not implied.
     */
    public boolean revokeLocalBrowserSession(byte[] cookieHash, Instant now) {
        if (cookieHash == null || cookieHash.length != 32 || now == null) {
            throw new IllegalArgumentException("A SHA-256 browser cookie hash and time are required");
        }
        BrowserSessionRecord browserSession = repository.findForAccountEnrollment(cookieHash, now)
                .orElse(null);
        return browserSession != null && repository.revokeBrowserSessionAndMarkAccountsPending(browserSession.id(), now);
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
                    now,
                    credentials.providerSessionId()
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
        return associatedData(browserSessionId, accountSessionId,
                credentials.issuer(), credentials.subject(), credentials.clientId(),
                credentials.realm(), encryptionKeyId, tokenPurpose);
    }

    private static byte[] associatedData(
            UUID browserSessionId, UUID accountSessionId, String issuer, String subject,
            String clientId, String realm, String encryptionKeyId, String tokenPurpose
    ) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream data = new DataOutputStream(bytes)) {
                data.writeUTF(AAD_VERSION);
                data.writeUTF(browserSessionId.toString());
                data.writeUTF(accountSessionId.toString());
                data.writeUTF(issuer);
                data.writeUTF(subject);
                data.writeUTF(clientId);
                data.writeUTF(realm);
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