package com.easadv.enterpriseorderplatform.sessions.application;

import com.easadv.enterpriseorderplatform.sessions.application.contract.AccountSessionRefreshLease;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRepository;
import com.easadv.enterpriseorderplatform.sessions.application.contract.TokenCipher;
import com.easadv.enterpriseorderplatform.sessions.infrastructure.oauth2.OidcRefreshTokenClient;
import com.easadv.enterpriseorderplatform.sessions.infrastructure.oauth2.OidcRefreshTokenClient.RefreshedTokens;
import com.easadv.enterpriseorderplatform.sessions.infrastructure.oauth2.OidcRefreshTokenClient.TokenRefreshException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;

/**
 * Coordinates one rotating OIDC refresh without holding a database transaction
 * while the identity provider is contacted.
 *
 * <p>The lease claim commits before the provider call. Completion or the
 * reauthentication transition is a separate conditional database operation.
 * Ambiguous provider outcomes never release the lease for reuse of the old token.</p>
 */
@Service
@ConditionalOnProperty(prefix = "app.bff", name = "enabled", havingValue = "true")
@ConditionalOnProperty(prefix = "app.bff.oauth2-client", name = "enabled", havingValue = "true")
public class AccountSessionTokenRefreshService {

    private static final Duration ACCESS_TOKEN_REFRESH_SKEW = Duration.ofSeconds(60);
    private static final Duration REFRESH_LEASE_DURATION = Duration.ofSeconds(30);
    private static final String AAD_VERSION = "eop-bff-token-v1";

    private final BrowserSessionRepository repository;
    private final TokenCipher tokenCipher;
    private final ClientRegistrationRepository registrations;
    private final OidcRefreshTokenClient refreshClient;
    private final Clock clock;

    public AccountSessionTokenRefreshService(
            BrowserSessionRepository repository,
            TokenCipher tokenCipher,
            ClientRegistrationRepository registrations,
            OidcRefreshTokenClient refreshClient
    ) {
        this(repository, tokenCipher, registrations, refreshClient, Clock.systemUTC());
    }

    AccountSessionTokenRefreshService(
            BrowserSessionRepository repository,
            TokenCipher tokenCipher,
            ClientRegistrationRepository registrations,
            OidcRefreshTokenClient refreshClient,
            Clock clock
    ) {
        this.repository = repository;
        this.tokenCipher = tokenCipher;
        this.registrations = registrations;
        this.refreshClient = refreshClient;
        this.clock = java.util.Objects.requireNonNull(clock, "clock must not be null");
    }

    /**
     * Refreshes only when the access token expires within the configured safety
     * window. The NOT_SUPPORTED boundary suspends any caller transaction so the
     * JDBC lease claim is committed before the provider network request begins.
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public Result refreshIfExpiring(UUID accountSessionId, Instant now) {
        if (accountSessionId == null || now == null) {
            throw new IllegalArgumentException("Account session id and current time are required");
        }

        Optional<Instant> activeExpiry = repository.findActiveAccessTokenExpiresAt(accountSessionId, now);
        if (activeExpiry.isEmpty()) {
            return Result.SESSION_NOT_ACTIVE;
        }
        if (activeExpiry.get().isAfter(now.plus(ACCESS_TOKEN_REFRESH_SKEW))) {
            return Result.NOT_REQUIRED;
        }

        Instant claimTime = clock.instant();
        Optional<Instant> retryAfter = repository.findActiveProviderRetryAfter(accountSessionId, claimTime);
        if (retryAfter.isPresent() && retryAfter.get().isAfter(claimTime)) {
            return Result.PROVIDER_COOLDOWN;
        }
        UUID leaseId = UUID.randomUUID();
        Optional<AccountSessionRefreshLease> claimed = repository.claimRefreshLease(
                accountSessionId, leaseId, claimTime, claimTime.plus(REFRESH_LEASE_DURATION));
        if (claimed.isEmpty()) {
            Optional<Instant> concurrentRetryAfter =
                    repository.findActiveProviderRetryAfter(accountSessionId, claimTime);
            return concurrentRetryAfter.filter(value -> value.isAfter(claimTime)).isPresent()
                    ? Result.PROVIDER_COOLDOWN : Result.LEASE_NOT_ACQUIRED;
        }

        AccountSessionRefreshLease lease = claimed.get();
        if (lease.refreshTokenExpiresAt() != null
                && !lease.refreshTokenExpiresAt().isAfter(claimTime)) {
            repository.markReauthenticationRequired(
                    accountSessionId, lease.leaseId(), lease.rowVersion(), clock.instant());
            return Result.REAUTHENTICATION_REQUIRED;
        }

        ClientRegistration registration;
        try {
            registration = registrationFor(lease);
        } catch (RuntimeException exception) {
            repository.releaseRefreshLease(accountSessionId, lease.leaseId());
            throw exception;
        }

        byte[] refreshToken = null;
        byte[] newAccessToken = null;
        byte[] newRefreshToken = null;
        byte[] encryptedAccessToken = null;
        byte[] encryptedRefreshToken = null;
        try {
            refreshToken = tokenCipher.decrypt(
                    lease.refreshTokenCiphertext(),
                    associatedData(lease, "refresh")
            );
        } catch (RuntimeException exception) {
            repository.markReauthenticationRequired(
                    accountSessionId, lease.leaseId(), lease.rowVersion(), clock.instant());
            return Result.REAUTHENTICATION_REQUIRED;
        }

        try {
            String refreshTokenValue = new String(refreshToken, StandardCharsets.UTF_8);
            RefreshedTokens refreshed = refreshClient.refresh(registration, refreshTokenValue);
            newAccessToken = refreshed.accessToken().getBytes(StandardCharsets.UTF_8);
            newRefreshToken = refreshed.refreshToken().getBytes(StandardCharsets.UTF_8);

            String targetEncryptionKeyId = tokenCipher.activeKeyId();
            if (targetEncryptionKeyId == null || targetEncryptionKeyId.isBlank()) {
                targetEncryptionKeyId = lease.encryptionKeyId();
            }
            encryptedAccessToken = tokenCipher.encrypt(
                    newAccessToken, associatedData(lease, targetEncryptionKeyId, "access"));
            encryptedRefreshToken = tokenCipher.encrypt(
                    newRefreshToken, associatedData(lease, targetEncryptionKeyId, "refresh"));

            Instant completedAt = clock.instant();
            Instant refreshExpiresAt = refreshed.refreshTokenExpiresAt() != null
                    ? refreshed.refreshTokenExpiresAt() : lease.refreshTokenExpiresAt();

            boolean completed = repository.completeTokenRefresh(
                    accountSessionId,
                    lease.leaseId(),
                    lease.rowVersion(),
                    encryptedAccessToken,
                    encryptedRefreshToken,
                    targetEncryptionKeyId,
                    refreshed.accessTokenExpiresAt(),
                    refreshExpiresAt,
                    completedAt
            );
            return completed ? Result.REFRESHED : Result.STALE_LEASE;
        } catch (TokenRefreshException exception) {
            if (exception.outcome() == OidcRefreshTokenClient.Outcome.REJECTED) {
                Optional<Instant> recordedRetryAfter = repository.recordProviderRejection(
                        accountSessionId, lease.leaseId(), lease.rowVersion(), clock.instant());
                return recordedRetryAfter.isPresent() ? Result.PROVIDER_REJECTED : Result.STALE_LEASE;
            }
            repository.markReauthenticationRequired(
                    accountSessionId, lease.leaseId(), lease.rowVersion(), clock.instant());
            return Result.REAUTHENTICATION_REQUIRED;
        } catch (RuntimeException exception) {
            // After the provider call starts, an unexpected failure may follow token rotation.
            repository.markReauthenticationRequired(
                    accountSessionId, lease.leaseId(), lease.rowVersion(), clock.instant());
            return Result.REAUTHENTICATION_REQUIRED;
        } finally {
            clear(refreshToken);
            clear(newAccessToken);
            clear(newRefreshToken);
            clear(encryptedAccessToken);
            clear(encryptedRefreshToken);
        }
    }

    private ClientRegistration registrationFor(AccountSessionRefreshLease lease) {
        ClientRegistration customer = registrations.findByRegistrationId("customer-bff");
        ClientRegistration staff = registrations.findByRegistrationId("staff-bff");

        ClientRegistration match = matches(customer, lease) ? customer
                : matches(staff, lease) ? staff : null;
        if (match == null) {
            throw new IllegalStateException("No allowlisted OIDC registration matches the account session");
        }
        return match;
    }

    private static boolean matches(ClientRegistration registration, AccountSessionRefreshLease lease) {
        return registration != null
                && lease.clientId().equals(registration.getClientId())
                && lease.issuer().equals(registration.getProviderDetails().getIssuerUri())
                && realmFromIssuer(lease.issuer()).equals(lease.realm());
    }

    private static String realmFromIssuer(String issuer) {
        try {
            java.net.URI uri = java.net.URI.create(issuer);
            if (!uri.isAbsolute() || uri.getHost() == null || uri.getRawQuery() != null
                    || uri.getRawFragment() != null || uri.getPath() == null) {
                return "";
            }
            String[] segments = uri.getPath().split("/");
            return segments.length == 3 && "realms".equals(segments[1]) ? segments[2] : "";
        } catch (IllegalArgumentException exception) {
            return "";
        }
    }

    private static byte[] associatedData(AccountSessionRefreshLease lease, String purpose) {
        return associatedData(lease, lease.encryptionKeyId(), purpose);
    }

    private static byte[] associatedData(
            AccountSessionRefreshLease lease, String encryptionKeyId, String purpose
    ) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream data = new DataOutputStream(bytes)) {
                data.writeUTF(AAD_VERSION);
                data.writeUTF(lease.browserSessionId().toString());
                data.writeUTF(lease.accountSessionId().toString());
                data.writeUTF(lease.issuer());
                data.writeUTF(lease.subject());
                data.writeUTF(lease.clientId());
                data.writeUTF(lease.realm());
                data.writeUTF(encryptionKeyId);
                data.writeUTF(purpose);
            }
            return bytes.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to create token encryption context", exception);
        }
    }

    private static void clear(byte[] value) {
        if (value != null) {
            Arrays.fill(value, (byte) 0);
        }
    }

    /** Seconds until the persisted provider cooldown expires; minimum one for HTTP Retry-After. */
    public long retryAfterSeconds(UUID accountSessionId, Instant now) {
        Optional<Instant> retryAfter = repository.findActiveProviderRetryAfter(accountSessionId, now);
        if (retryAfter.isEmpty()) {
            return 1;
        }
        long seconds = Duration.between(now, retryAfter.get()).getSeconds();
        return Math.max(1, seconds + (Duration.between(now, retryAfter.get()).toNanosPart() > 0 ? 1 : 0));
    }

    public enum Result {
        REFRESHED,
        NOT_REQUIRED,
        LEASE_NOT_ACQUIRED,
        SESSION_NOT_ACTIVE,
        REAUTHENTICATION_REQUIRED,
        PROVIDER_REJECTED,
        PROVIDER_COOLDOWN,
        STALE_LEASE
    }
}
