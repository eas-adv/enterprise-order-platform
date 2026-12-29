package com.easadv.enterpriseorderplatform.sessions.infrastructure.persistence;

import com.easadv.enterpriseorderplatform.EnterpriseOrderPlatformApplication;
import com.easadv.enterpriseorderplatform.sessions.application.BrowserSessionApplicationService;
import com.easadv.enterpriseorderplatform.sessions.application.contract.AccountSessionCredentials;
import com.easadv.enterpriseorderplatform.sessions.application.contract.CreatedBrowserSession;
import com.easadv.enterpriseorderplatform.sessions.application.contract.AccountSessionRecord;
import com.easadv.enterpriseorderplatform.sessions.application.contract.AccountSessionRevocationTask;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRecord;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionAccount;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionContext;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRepository;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BffMaintenanceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.sql.Timestamp;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = EnterpriseOrderPlatformApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles("test")
@Testcontainers
class JdbcBrowserSessionRepositoryTest {

    private static final byte[] ENCRYPTED_ACCESS = new byte[]{11, 12, 13};
    private static final byte[] ENCRYPTED_REFRESH = new byte[]{21, 22, 23};

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:19.0-alpine3.25")
            .withDatabaseName("enterprise_order_platform")
            .withUsername("eop_test")
            .withPassword("eop_test_password");

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("app.bff.enabled", () -> "true");
        registry.add("EOP_BFF_TOKEN_ENCRYPTION_ACTIVE_KEY_ID", () -> "test-key-v1");
        registry.add("EOP_BFF_TOKEN_ENCRYPTION_KEYS_JSON",
                () -> "{\"test-key-v1\":\"MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=\"}");
        registry.add("app.bff.maintenance.poll-interval-ms", () -> "3600000");
        registry.add("app.bff.maintenance.initial-delay-ms", () -> "3600000");
        registry.add("app.bff.token-encryption.rotation-poll-interval-ms", () -> "3600000");
        registry.add("app.bff.token-encryption.rotation-initial-delay-ms", () -> "3600000");
    }

    @Autowired
    private BrowserSessionRepository repository;

    @Autowired
    private BrowserSessionApplicationService applicationService;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private BffMaintenanceRepository maintenance;

    @BeforeEach
    void cleanSessionTables() {
        jdbc.update("DELETE FROM sessions.oidc_authorization_request");
        jdbc.update("DELETE FROM sessions.account_session");
        jdbc.update("DELETE FROM sessions.browser_session");
    }

    @Test
    void persistsOpaqueSessionAndOnlyFindsItWhileValid() {
        Instant now = Instant.now();
        UUID sessionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        byte[] cookieHash = new byte[32];
        cookieHash[0] = 42;
        repository.create(session(sessionId, cookieHash, now));

        assertTrue(repository.findActiveByCookieHash(cookieHash, now).isEmpty());
        assertTrue(repository.addAccount(account(accountId, sessionId, now), now));
        assertTrue(repository.selectActiveAccount(sessionId, accountId, 0, now.plusSeconds(1)));

        BrowserSessionRecord found = repository.findActiveByCookieHash(cookieHash, now.plusSeconds(1))
                .orElseThrow();

        assertEquals(sessionId, found.id());
        assertArrayEquals(cookieHash, found.cookieHash());
        assertEquals(accountId, found.activeAccountId());
        assertEquals(1, found.contextVersion());
        assertTrue(repository.findActiveByCookieHash(cookieHash, now.plusSeconds(7200)).isEmpty());
        assertTrue(repository.revokeBrowserSessionAndMarkAccountsPending(sessionId, now.plusSeconds(2)));
        assertTrue(repository.findActiveByCookieHash(cookieHash, now.plusSeconds(3)).isEmpty());
        assertFalse(repository.revokeBrowserSessionAndMarkAccountsPending(sessionId, now.plusSeconds(4)));
    }

    @Test
    void resolvesAccessTokenExpiryOnlyForTheSelectedActiveAccount() {
        Instant now = Instant.now();
        UUID sessionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        repository.create(session(sessionId, hash(17), now));
        assertTrue(repository.addAccount(account(accountId, sessionId, now), now));

        assertTrue(repository.findActiveAccessTokenExpiresAt(accountId, now).isEmpty());
        assertTrue(repository.selectActiveAccount(sessionId, accountId, 0, now.plusSeconds(1)));
        assertEquals(now.plusSeconds(300).toEpochMilli(),
                repository.findActiveAccessTokenExpiresAt(accountId, now.plusSeconds(2))
                        .orElseThrow().toEpochMilli());

        assertEquals(1, jdbc.update(
                "UPDATE sessions.account_session SET status = 'REAUTH_REQUIRED' WHERE id = ?",
                accountId
        ));
        assertTrue(repository.findActiveAccessTokenExpiresAt(accountId, now.plusSeconds(3)).isEmpty());
    }

    @Test
    void doesNotResolveBrowserSessionWhenSelectedAccountRequiresReauthentication() {
        Instant now = Instant.now();
        UUID sessionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        byte[] cookieHash = hash(7);
        repository.create(session(sessionId, cookieHash, now));
        assertTrue(repository.addAccount(account(accountId, sessionId, now), now));
        assertTrue(repository.selectActiveAccount(sessionId, accountId, 0, now.plusSeconds(1)));

        assertEquals(1, jdbc.update(
                "UPDATE sessions.account_session SET status = 'REAUTH_REQUIRED' WHERE id = ?",
                accountId
        ));

        assertTrue(repository.findActiveByCookieHash(cookieHash, now.plusSeconds(2)).isEmpty());
    }

    @Test
    void switchesOnlyOwnedActiveAccountUsingExpectedContextVersion() {
        Instant now = Instant.now();
        UUID sessionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        repository.create(session(sessionId, hash(1), now));
        assertTrue(repository.addAccount(account(accountId, sessionId, now), now));

        assertTrue(repository.selectActiveAccount(sessionId, accountId, 0, now.plusSeconds(1)));
        assertFalse(repository.selectActiveAccount(sessionId, accountId, 0, now.plusSeconds(2)));
        assertFalse(repository.selectActiveAccount(
                UUID.randomUUID(), accountId, 1, now.plusSeconds(2)));

        BrowserSessionRecord selected = repository.findActiveByCookieHash(hash(1), now.plusSeconds(2))
                .orElseThrow();
        assertEquals(accountId, selected.activeAccountId());
        assertEquals(1, selected.contextVersion());

        assertTrue(repository.revokeBrowserSessionAndMarkAccountsPending(sessionId, now.plusSeconds(3)));
        assertTrue(repository.findActiveByCookieHash(hash(1), now.plusSeconds(4)).isEmpty());
    }

    @Test
    void rejectsAccountSelectionWhenAccountBelongsToAnotherBrowserSession() {
        Instant now = Instant.now();
        UUID ownerSession = UUID.randomUUID();
        UUID otherSession = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        repository.create(session(ownerSession, hash(2), now));
        repository.create(session(otherSession, hash(3), now));
        assertTrue(repository.addAccount(account(accountId, ownerSession, now), now));

        assertFalse(repository.selectActiveAccount(otherSession, accountId, 0, now.plusSeconds(1)));
        assertTrue(repository.findActiveByCookieHash(hash(3), now.plusSeconds(1)).isEmpty());
    }

    @Test
    void rejectsAccountAttachmentToRevokedOrExpiredBrowserSession() {
        Instant now = Instant.now();
        UUID revokedSessionId = UUID.randomUUID();
        repository.create(session(revokedSessionId, hash(5), now));
        assertTrue(repository.revokeBrowserSessionAndMarkAccountsPending(revokedSessionId, now.plusSeconds(1)));
        assertFalse(repository.addAccount(
                account(UUID.randomUUID(), revokedSessionId, now.plusSeconds(2)),
                now.plusSeconds(2)
        ));

        UUID expiredSessionId = UUID.randomUUID();
        BrowserSessionRecord expired = new BrowserSessionRecord(
                expiredSessionId, hash(6), null, 0, now, now, now.plusSeconds(1), null
        );
        repository.create(expired);
        assertFalse(repository.addAccount(
                account(UUID.randomUUID(), expiredSessionId, now),
                now.plusSeconds(2)
        ));
    }

    @Test
    void concurrentAccountSelectionsWithSameContextVersionHaveExactlyOneWinner() throws Exception {
        Instant now = Instant.now();
        UUID sessionId = UUID.randomUUID();
        UUID firstAccountId = UUID.randomUUID();
        UUID secondAccountId = UUID.randomUUID();
        byte[] cookieHash = hash(4);

        repository.create(session(sessionId, cookieHash, now));
        assertTrue(repository.addAccount(account(firstAccountId, sessionId, now), now));
        assertTrue(repository.addAccount(account(secondAccountId, sessionId, now), now));

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> {
                ready.countDown();
                start.await();
                return repository.selectActiveAccount(sessionId, firstAccountId, 0, now.plusSeconds(1));
            });
            var second = executor.submit(() -> {
                ready.countDown();
                start.await();
                return repository.selectActiveAccount(sessionId, secondAccountId, 0, now.plusSeconds(1));
            });

            assertTrue(ready.await(5, TimeUnit.SECONDS), "Both selection attempts should be ready");
            start.countDown();

            boolean firstSelected = first.get(10, TimeUnit.SECONDS);
            boolean secondSelected = second.get(10, TimeUnit.SECONDS);
            assertEquals(1, (firstSelected ? 1 : 0) + (secondSelected ? 1 : 0));
        }

        BrowserSessionRecord selected = repository.findActiveByCookieHash(cookieHash, now.plusSeconds(2))
                .orElseThrow();
        assertTrue(selected.activeAccountId().equals(firstAccountId)
                || selected.activeAccountId().equals(secondAccountId));
        assertEquals(1, selected.contextVersion());
    }

    @Test
    void createsBrowserSessionAndInitialAccountAtomicallyWithEncryptedTokens() {
        Instant now = Instant.now();
        CreatedBrowserSession created = applicationService.create(
                credentials("initial", now), now, Duration.ofHours(2)
        );
        byte[] cookieHash = hashCookie(created.cookieValue());

        BrowserSessionRecord persisted = repository.findActiveByCookieHash(cookieHash, now)
                .orElseThrow();
        assertEquals(created.browserSessionId(), persisted.id());
        assertEquals(created.activeAccountSessionId(), persisted.activeAccountId());
        assertEquals(1, persisted.contextVersion());

        byte[] ciphertext = jdbc.queryForObject(
                "SELECT access_token_ciphertext FROM sessions.account_session WHERE id = ?",
                byte[].class,
                created.activeAccountSessionId()
        );
        assertNotNull(ciphertext);
        assertFalse(java.util.Arrays.equals(
                "access-token-initial".getBytes(StandardCharsets.UTF_8), ciphertext
        ));
        assertEquals(1, jdbc.queryForObject(
                "SELECT count(*) FROM sessions.account_session WHERE browser_session_id = ?",
                Integer.class,
                created.browserSessionId()
        ));
    }

    @Test
    void addsAccountWithoutSwitchingAndSupportsExplicitSelectionAndLocalRevocation() {
        Instant now = Instant.now();
        CreatedBrowserSession created = applicationService.create(
                credentials("first", now), now, Duration.ofHours(2)
        );
        byte[] cookieHash = hashCookie(created.cookieValue());

        UUID secondAccountId = applicationService.addAccount(
                cookieHash, credentials("second", now.plusSeconds(1)), now.plusSeconds(1)
        );

        BrowserSessionRecord afterAdd = repository.findActiveByCookieHash(
                cookieHash, now.plusSeconds(2)
        ).orElseThrow();
        assertEquals(created.activeAccountSessionId(), afterAdd.activeAccountId());
        assertEquals(2, afterAdd.contextVersion());

        assertTrue(applicationService.selectActiveAccount(
                cookieHash, secondAccountId, 2, now.plusSeconds(3)
        ));
        BrowserSessionRecord afterSwitch = repository.findActiveByCookieHash(
                cookieHash, now.plusSeconds(3)
        ).orElseThrow();
        assertEquals(secondAccountId, afterSwitch.activeAccountId());
        assertEquals(3, afterSwitch.contextVersion());

        assertTrue(applicationService.revokeLocalBrowserSession(cookieHash, now.plusSeconds(4)));
        assertFalse(applicationService.revokeLocalBrowserSession(cookieHash, now.plusSeconds(5)));
    }


    @Test
    void claimsRefreshLeaseOnceAndAtomicallyReplacesBothCiphertexts() {
        Instant now = Instant.now();
        UUID sessionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        UUID firstLeaseId = UUID.randomUUID();
        byte[] cookieHash = hash(11);
        repository.create(session(sessionId, cookieHash, now));
        assertTrue(repository.addAccount(account(accountId, sessionId, now), now));
        assertTrue(repository.selectActiveAccount(sessionId, accountId, 0, now));

        var lease = repository.claimRefreshLease(
                accountId, firstLeaseId, now.plusSeconds(2), now.plusSeconds(30)
        ).orElseThrow();

        assertEquals(firstLeaseId, lease.leaseId());
        assertEquals(1, lease.rowVersion());
        assertArrayEquals(ENCRYPTED_REFRESH, lease.refreshTokenCiphertext());
        assertTrue(repository.claimRefreshLease(
                accountId, UUID.randomUUID(), now.plusSeconds(3), now.plusSeconds(30)
        ).isEmpty());

        byte[] newAccessCiphertext = new byte[]{31, 32, 33};
        byte[] newRefreshCiphertext = new byte[]{41, 42, 43};
        assertTrue(repository.completeTokenRefresh(
                accountId, firstLeaseId, lease.rowVersion(),
                newAccessCiphertext, newRefreshCiphertext, "test-key-v2",
                now.plusSeconds(600), now.plusSeconds(3600), now.plusSeconds(4)
        ));
        assertFalse(repository.completeTokenRefresh(
                accountId, firstLeaseId, lease.rowVersion(),
                newAccessCiphertext, newRefreshCiphertext, "test-key-v2",
                now.plusSeconds(600), now.plusSeconds(3600), now.plusSeconds(5)
        ));

        assertArrayEquals(newAccessCiphertext, jdbc.queryForObject(
                "SELECT access_token_ciphertext FROM sessions.account_session WHERE id = ?",
                byte[].class, accountId
        ));
        assertArrayEquals(newRefreshCiphertext, jdbc.queryForObject(
                "SELECT refresh_token_ciphertext FROM sessions.account_session WHERE id = ?",
                byte[].class, accountId
        ));
        assertEquals("test-key-v2", jdbc.queryForObject(
                "SELECT encryption_key_id FROM sessions.account_session WHERE id = ?",
                String.class, accountId
        ));
        assertEquals(0, jdbc.queryForObject(
                "SELECT provider_rejection_count FROM sessions.account_session WHERE id = ?",
                Integer.class, accountId));
        assertNull(jdbc.queryForObject(
                "SELECT provider_retry_after FROM sessions.account_session WHERE id = ?",
                java.sql.Timestamp.class, accountId));
        assertNull(jdbc.queryForObject(
                "SELECT refresh_lease_id FROM sessions.account_session WHERE id = ?",
                UUID.class, accountId
        ));
        assertEquals(2L, jdbc.queryForObject(
                "SELECT row_version FROM sessions.account_session WHERE id = ?",
                Long.class, accountId
        ));
    }

    @Test
    void definitiveProviderRejectionPersistsBackoffAndAllowsRefreshAfterCooldown() {
        Instant now = Instant.now();
        UUID sessionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        UUID leaseId = UUID.randomUUID();
        repository.create(session(sessionId, hash(20), now));
        assertTrue(repository.addAccount(account(accountId, sessionId, now), now));
        assertTrue(repository.selectActiveAccount(sessionId, accountId, 0, now));
        var lease = repository.claimRefreshLease(
                accountId, leaseId, now.plusSeconds(1), now.plusSeconds(31)
        ).orElseThrow();

        Instant rejectedAt = now.plusSeconds(2);
        Instant retryAfter = repository.recordProviderRejection(
                accountId, leaseId, lease.rowVersion(), rejectedAt
        ).orElseThrow();

        assertEquals(rejectedAt.plusSeconds(30).toEpochMilli(), retryAfter.toEpochMilli());
        assertEquals(1, jdbc.queryForObject(
                "SELECT provider_rejection_count FROM sessions.account_session WHERE id = ?",
                Integer.class, accountId));
        assertTrue(repository.findActiveProviderRetryAfter(accountId, now.plusSeconds(3)).isPresent());
        assertTrue(repository.claimRefreshLease(
                accountId, UUID.randomUUID(), now.plusSeconds(3), now.plusSeconds(33)
        ).isEmpty());
        var secondLease = repository.claimRefreshLease(
                accountId, UUID.randomUUID(), retryAfter, retryAfter.plusSeconds(30)
        ).orElseThrow();
        Instant secondRejectedAt = retryAfter.plusSeconds(1);
        Instant secondRetryAfter = repository.recordProviderRejection(
                accountId, secondLease.leaseId(), secondLease.rowVersion(), secondRejectedAt
        ).orElseThrow();
        assertEquals(secondRejectedAt.plusSeconds(60).toEpochMilli(), secondRetryAfter.toEpochMilli());
        assertEquals(2, jdbc.queryForObject(
                "SELECT provider_rejection_count FROM sessions.account_session WHERE id = ?",
                Integer.class, accountId));
    }

    @Test
    void doesNotClaimRefreshLeaseForAnAccountThatIsNoLongerSelected() {
        Instant now = Instant.now();
        UUID sessionId = UUID.randomUUID();
        UUID firstAccountId = UUID.randomUUID();
        UUID secondAccountId = UUID.randomUUID();
        repository.create(session(sessionId, hash(19), now));
        assertTrue(repository.addAccount(account(firstAccountId, sessionId, now), now));
        assertTrue(repository.addAccount(account(secondAccountId, sessionId, now), now));
        assertTrue(repository.selectActiveAccount(sessionId, firstAccountId, 0, now));
        assertTrue(repository.selectActiveAccount(sessionId, secondAccountId, 1, now.plusSeconds(1)));

        assertTrue(repository.claimRefreshLease(
                firstAccountId, UUID.randomUUID(), now.plusSeconds(2), now.plusSeconds(30)
        ).isEmpty());
        assertTrue(repository.claimRefreshLease(
                secondAccountId, UUID.randomUUID(), now.plusSeconds(2), now.plusSeconds(30)
        ).isPresent());
    }

    @Test
    void claimsExpiredRefreshTokenSoItCanBeMarkedForReauthentication() {
        Instant now = Instant.now();
        UUID sessionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        UUID leaseId = UUID.randomUUID();
        repository.create(session(sessionId, hash(18), now));
        assertTrue(repository.addAccount(account(accountId, sessionId, now), now));
        assertTrue(repository.selectActiveAccount(sessionId, accountId, 0, now));
        Instant expiredAt = now.minusSeconds(1);
        assertEquals(1, jdbc.update(
                "UPDATE sessions.account_session SET refresh_token_expires_at = ? WHERE id = ?",
                java.sql.Timestamp.from(expiredAt), accountId
        ));

        var lease = repository.claimRefreshLease(
                accountId, leaseId, now.plusSeconds(1), now.plusSeconds(30)
        ).orElseThrow();

        assertEquals(expiredAt.toEpochMilli(), lease.refreshTokenExpiresAt().toEpochMilli());
        assertTrue(repository.markReauthenticationRequired(
                accountId, leaseId, lease.rowVersion(), now.plusSeconds(2)
        ));
    }

    @Test
    void ambiguousRefreshOutcomeRequiresReauthenticationAndCannotReuseStoredRefreshToken() {
        Instant now = Instant.now();
        UUID sessionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        UUID leaseId = UUID.randomUUID();
        byte[] cookieHash = hash(13);
        repository.create(session(sessionId, cookieHash, now));
        assertTrue(repository.addAccount(account(accountId, sessionId, now), now));
        assertTrue(repository.selectActiveAccount(sessionId, accountId, 0, now));

        var lease = repository.claimRefreshLease(
                accountId, leaseId, now.plusSeconds(1), now.plusSeconds(30)
        ).orElseThrow();

        assertTrue(repository.markReauthenticationRequired(
                accountId, leaseId, lease.rowVersion(), now.plusSeconds(2)
        ));
        assertFalse(repository.markReauthenticationRequired(
                accountId, leaseId, lease.rowVersion(), now.plusSeconds(3)
        ));
        assertEquals("REAUTH_REQUIRED", jdbc.queryForObject(
                "SELECT status FROM sessions.account_session WHERE id = ?",
                String.class, accountId
        ));
        assertNull(jdbc.queryForObject(
                "SELECT refresh_lease_id FROM sessions.account_session WHERE id = ?",
                UUID.class, accountId
        ));
        assertTrue(repository.claimRefreshLease(
                accountId, UUID.randomUUID(), now.plusSeconds(4), now.plusSeconds(40)
        ).isEmpty());
        assertTrue(repository.findActiveByCookieHash(cookieHash, now.plusSeconds(4)).isEmpty());
    }

    @Test
    void staleRefreshWorkerCannotRequireReauthenticationAfterLeaseWasTakenOver() {
        Instant now = Instant.now();
        UUID sessionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        UUID firstLeaseId = UUID.randomUUID();
        UUID secondLeaseId = UUID.randomUUID();
        repository.create(session(sessionId, hash(14), now));
        assertTrue(repository.addAccount(account(accountId, sessionId, now), now));
        assertTrue(repository.selectActiveAccount(sessionId, accountId, 0, now));

        var first = repository.claimRefreshLease(
                accountId, firstLeaseId, now.plusSeconds(1), now.plusSeconds(5)
        ).orElseThrow();
        repository.claimRefreshLease(
                accountId, secondLeaseId, now.plusSeconds(6), now.plusSeconds(20)
        ).orElseThrow();

        assertFalse(repository.markReauthenticationRequired(
                accountId, firstLeaseId, first.rowVersion(), now.plusSeconds(7)
        ));
        assertEquals("ACTIVE", jdbc.queryForObject(
                "SELECT status FROM sessions.account_session WHERE id = ?",
                String.class, accountId
        ));
    }

    @Test
    void expiredRefreshLeaseCanBeTakenOverButOldLeaseCannotReleaseOrCompleteIt() {
        Instant now = Instant.now();
        UUID sessionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        UUID firstLeaseId = UUID.randomUUID();
        UUID secondLeaseId = UUID.randomUUID();
        repository.create(session(sessionId, hash(12), now));
        assertTrue(repository.addAccount(account(accountId, sessionId, now), now));
        assertTrue(repository.selectActiveAccount(sessionId, accountId, 0, now));

        var first = repository.claimRefreshLease(
                accountId, firstLeaseId, now.plusSeconds(1), now.plusSeconds(5)
        ).orElseThrow();
        var second = repository.claimRefreshLease(
                accountId, secondLeaseId, now.plusSeconds(6), now.plusSeconds(20)
        ).orElseThrow();

        assertEquals(2, second.rowVersion());
        assertFalse(repository.releaseRefreshLease(accountId, firstLeaseId));
        assertFalse(repository.completeTokenRefresh(
                accountId, firstLeaseId, first.rowVersion(),
                new byte[]{1}, new byte[]{2}, "test-key-v1",
                now.plusSeconds(500), now.plusSeconds(1000), now.plusSeconds(7)
        ));
        assertTrue(repository.releaseRefreshLease(accountId, secondLeaseId));
    }

    @Test
    void successfulReauthenticationReplacesExistingPrincipalTokensWithoutCreatingADuplicate() {
        Instant now = Instant.now();
        CreatedBrowserSession created = applicationService.create(
                credentials("same-principal", now), now, Duration.ofHours(2));
        byte[] cookieHash = hashCookie(created.cookieValue());
        assertEquals(1, jdbc.update(
                "UPDATE sessions.account_session SET status = 'REAUTH_REQUIRED' WHERE id = ?",
                created.activeAccountSessionId()));

        UUID returned = applicationService.addAccount(
                cookieHash, credentials("same-principal", now.plusSeconds(2)), now.plusSeconds(2));

        assertEquals(created.activeAccountSessionId(), returned);
        assertEquals(1, jdbc.queryForObject(
                "SELECT count(*) FROM sessions.account_session WHERE browser_session_id = ?",
                Integer.class, created.browserSessionId()));
        assertEquals("ACTIVE", jdbc.queryForObject(
                "SELECT status FROM sessions.account_session WHERE id = ?",
                String.class, created.activeAccountSessionId()));
        assertEquals(1L, jdbc.queryForObject(
                "SELECT row_version FROM sessions.account_session WHERE id = ?",
                Long.class, created.activeAccountSessionId()));
    }

    @Test
    void listsOnlySafeNonRevokedAccountMetadataAndMarksTheActiveIdentity() {
        Instant now = Instant.now();
        UUID sessionId = UUID.randomUUID();
        UUID firstAccountId = UUID.randomUUID();
        UUID secondAccountId = UUID.randomUUID();
        repository.create(session(sessionId, hash(29), now));
        assertTrue(repository.addAccount(account(firstAccountId, sessionId, now), now));
        assertTrue(repository.addAccount(account(secondAccountId, sessionId, now.plusSeconds(1)), now));
        assertTrue(repository.selectActiveAccount(sessionId, secondAccountId, 0, now.plusSeconds(2)));

        var accounts = repository.findAccounts(sessionId, secondAccountId, now.plusSeconds(3));

        assertEquals(2, accounts.size());
        assertEquals(firstAccountId, accounts.get(0).accountId());
        assertFalse(accounts.get(0).active());
        assertEquals(secondAccountId, accounts.get(1).accountId());
        assertTrue(accounts.get(1).active());
        for (var account : accounts) {
            assertNotNull(account.issuer());
            assertNotNull(account.realm());
            assertNotNull(account.status());
            assertNotNull(account.accessTokenExpiresAt());
        }
    }

    private static AccountSessionCredentials credentials(String suffix, Instant now) {
        return new AccountSessionCredentials(
                "https://issuer.example/realm",
                "subject-" + suffix,
                "eop-bff",
                "realm",
                ("access-token-" + suffix).getBytes(StandardCharsets.UTF_8),
                ("refresh-token-" + suffix).getBytes(StandardCharsets.UTF_8),
                now.plusSeconds(300),
                now.plusSeconds(1800)
        );
    }

    private static byte[] hashCookie(String cookieValue) {
        try {
            byte[] secret = Base64.getUrlDecoder().decode(cookieValue);
            try {
                return MessageDigest.getInstance("SHA-256").digest(secret);
            } finally {
                java.util.Arrays.fill(secret, (byte) 0);
            }
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    @Test
    void accountRemovalSwitchesActiveContextAndRetriesExactProviderRevocationBeforeDeletingTokens() {
        Instant now = Instant.now();
        UUID sessionId = UUID.randomUUID();
        UUID firstAccountId = UUID.randomUUID();
        UUID secondAccountId = UUID.randomUUID();
        UUID firstSid = UUID.randomUUID();
        repository.create(session(sessionId, hash(41), now));
        AccountSessionRecord first = account(firstAccountId, sessionId, now);
        AccountSessionRecord firstWithSid = new AccountSessionRecord(
                first.id(), first.browserSessionId(), first.issuer(), first.subject(), first.clientId(), first.realm(),
                first.accessTokenCiphertext(), first.refreshTokenCiphertext(), first.encryptionKeyId(),
                first.accessTokenExpiresAt(), first.refreshTokenExpiresAt(), first.createdAt(), first.updatedAt(),
                firstSid.toString());
        assertTrue(repository.addAccount(firstWithSid, now));
        assertTrue(repository.addAccount(account(secondAccountId, sessionId, now.plusSeconds(1)), now));
        assertTrue(repository.selectActiveAccount(sessionId, firstAccountId, 0, now.plusSeconds(2)));

        assertTrue(repository.markAccountRevocationPending(sessionId, firstAccountId, 1L, now.plusSeconds(3)));
        BrowserSessionRecord switched = repository.findForAccountEnrollment(
                hash(41), now.plusSeconds(4)).orElseThrow();
        assertEquals(secondAccountId, switched.activeAccountId());
        assertEquals(2, switched.contextVersion());

        AccountSessionRevocationTask firstLease = repository.claimNextAccountRevocation(
                UUID.randomUUID(), now.plusSeconds(4), now.plusSeconds(70)).orElseThrow();
        assertEquals(firstAccountId, firstLease.accountSessionId());
        assertEquals(firstSid.toString(), firstLease.providerSessionId());
        assertTrue(repository.deferAccountRevocation(firstLease, now.plusSeconds(5)));
        assertTrue(repository.claimNextAccountRevocation(
                UUID.randomUUID(), now.plusSeconds(6), now.plusSeconds(30)).isEmpty());

        AccountSessionRevocationTask retry = repository.claimNextAccountRevocation(
                UUID.randomUUID(), now.plusSeconds(36), now.plusSeconds(90)).orElseThrow();
        assertEquals(firstAccountId, retry.accountSessionId());
        assertTrue(repository.completeAccountRevocation(retry, now.plusSeconds(37)));
        assertEquals(0, jdbc.queryForObject(
                "SELECT count(*) FROM sessions.account_session WHERE id = ?",
                Integer.class, firstAccountId));
        assertEquals(1, jdbc.queryForObject(
                "SELECT count(*) FROM sessions.account_session WHERE browser_session_id = ?",
                Integer.class, sessionId));
    }

    @Test
    void globalLogoutRevokesBrowserCookieAndQueuesEveryProviderSessionForCleanup() {
        Instant now = Instant.now();
        UUID sessionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        repository.create(session(sessionId, hash(42), now));
        assertTrue(repository.addAccount(account(accountId, sessionId, now), now));
        assertTrue(repository.selectActiveAccount(sessionId, accountId, 0, now.plusSeconds(1)));

        assertTrue(repository.revokeBrowserSessionAndMarkAccountsPending(sessionId, now.plusSeconds(2)));

        assertNotNull(jdbc.queryForObject(
                "SELECT revoked_at FROM sessions.browser_session WHERE id = ?",
                Timestamp.class, sessionId));
        assertEquals("REVOCATION_PENDING", jdbc.queryForObject(
                "SELECT status FROM sessions.account_session WHERE id = ?",
                String.class, accountId));
        assertTrue(repository.findForAccountEnrollment(hash(42), now.plusSeconds(3)).isEmpty());
    }

    @Test
    void removingTheOnlyActiveAccountLeavesAValidSessionWithNoActiveIdentity() {
        Instant now = Instant.now();
        UUID sessionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        repository.create(session(sessionId, hash(43), now));
        assertTrue(repository.addAccount(account(accountId, sessionId, now), now));
        assertTrue(repository.selectActiveAccount(sessionId, accountId, 0, now.plusSeconds(1)));

        assertTrue(repository.markAccountRevocationPending(sessionId, accountId, 1L, now.plusSeconds(2)));

        BrowserSessionRecord session = repository.findForAccountEnrollment(
                hash(43), now.plusSeconds(3)).orElseThrow();
        assertNull(session.activeAccountId());
        assertEquals(2, session.contextVersion());
        var accounts = repository.findAccounts(sessionId, null, now.plusSeconds(3));
        assertEquals(1, accounts.size());
        assertEquals("REVOCATION_PENDING", accounts.getFirst().status());
        assertFalse(accounts.getFirst().active());
        BrowserSessionContext context = new BrowserSessionContext(
                sessionId, null, session.contextVersion(), session.expiresAt(), accounts);
        assertNull(context.activeAccountId());
    }

    @Test
    void addingAnotherAccountIncrementsTheGlobalContextVersionWithoutSwitchingIdentity() {
        Instant now = Instant.now();
        UUID sessionId = UUID.randomUUID();
        UUID activeAccountId = UUID.randomUUID();
        UUID addedAccountId = UUID.randomUUID();
        repository.create(session(sessionId, hash(44), now));
        assertTrue(repository.addAccount(account(activeAccountId, sessionId, now), now));
        assertTrue(repository.selectActiveAccount(sessionId, activeAccountId, 0, now.plusSeconds(1)));

        assertTrue(repository.addAccount(account(addedAccountId, sessionId, now.plusSeconds(2)), now.plusSeconds(2)));

        BrowserSessionRecord context = repository.findForAccountEnrollment(
                hash(44), now.plusSeconds(3)).orElseThrow();
        assertEquals(2, context.contextVersion());
        assertEquals(activeAccountId, context.activeAccountId());
    }

    @Test
    void accountRevocationRejectsAStaleContextVersionAtomically() {
        Instant now = Instant.now();
        UUID sessionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        repository.create(session(sessionId, hash(46), now));
        assertTrue(repository.addAccount(account(accountId, sessionId, now), now));
        assertTrue(repository.selectActiveAccount(sessionId, accountId, 0, now.plusSeconds(1)));

        assertFalse(repository.markAccountRevocationPending(
                sessionId, accountId, 2, now.plusSeconds(2)));

        BrowserSessionRecord current = repository.findForAccountEnrollment(
                hash(46), now.plusSeconds(3)).orElseThrow();
        assertEquals(1, current.contextVersion());
        assertEquals("ACTIVE", jdbc.queryForObject(
                "SELECT status FROM sessions.account_session WHERE id = ?",
                String.class, accountId));
    }

    @Test
    void localLogoutDeletesEncryptedAccountRowsAndRetentionRemovesTheRevokedSession() {
        Instant now = Instant.now();
        UUID sessionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        repository.create(session(sessionId, hash(51), now));
        assertTrue(repository.addAccount(account(accountId, sessionId, now), now));

        assertTrue(repository.revokeBrowserSessionLocally(sessionId, now.plusSeconds(1)));

        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM sessions.account_session WHERE browser_session_id = ?",
                Integer.class, sessionId));
        assertNotNull(jdbc.queryForObject(
                "SELECT revoked_at FROM sessions.browser_session WHERE id = ?",
                Timestamp.class, sessionId));
        assertEquals(1, maintenance.purgeRevokedBrowserSessionsWithoutAccounts(10));
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM sessions.browser_session WHERE id = ?",
                Integer.class, sessionId));
    }

    @Test
    void expiredBrowserSessionDeletesLocalTokensWhenProviderRevocationIsUnavailable() {
        Instant now = Instant.now();
        UUID sessionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        repository.create(new BrowserSessionRecord(
                sessionId, hash(52), null, 0, now.minusSeconds(60), now,
                now.plusSeconds(1), null));
        assertTrue(repository.addAccount(account(accountId, sessionId, now), now));

        assertEquals(1, maintenance.expireBrowserSessions(now.plusSeconds(2), 10, false));
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM sessions.account_session WHERE id = ?",
                Integer.class, accountId));
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM sessions.browser_session WHERE id = ?",
                Integer.class, sessionId));
    }

    @Test
    void expiredBrowserSessionQueuesProviderRevocationUntilTheWorkerCompletes() {
        Instant now = Instant.now();
        UUID sessionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        repository.create(new BrowserSessionRecord(
                sessionId, hash(53), null, 0, now.minusSeconds(60), now,
                now.plusSeconds(1), null));
        assertTrue(repository.addAccount(account(accountId, sessionId, now), now));

        assertEquals(1, maintenance.expireBrowserSessions(now.plusSeconds(2), 10, true));
        assertEquals("REVOCATION_PENDING", jdbc.queryForObject(
                "SELECT status FROM sessions.account_session WHERE id = ?",
                String.class, accountId));
        assertNotNull(jdbc.queryForObject(
                "SELECT revoked_at FROM sessions.browser_session WHERE id = ?",
                Timestamp.class, sessionId));
        assertEquals(0, maintenance.purgeRevokedBrowserSessionsWithoutAccounts(10));

        jdbc.update("DELETE FROM sessions.account_session WHERE id = ?", accountId);
        assertEquals(1, maintenance.purgeRevokedBrowserSessionsWithoutAccounts(10));
    }

    @Test
    void purgesExpiredOidcTransactionsWithoutDeletingLiveTransactions() {
        Instant now = Instant.now();
        byte[] expiredState = hash(54);
        byte[] liveState = hash(55);
        byte[] transactionHash = hash(56);
        byte[] encryptedRequest = new byte[] { 1, 2, 3 };
        jdbc.update("""
                INSERT INTO sessions.oidc_authorization_request(
                    state_hash, browser_transaction_hash, request_ciphertext, created_at, expires_at
                ) VALUES (?, ?, ?, ?, ?)
                """, expiredState, transactionHash, encryptedRequest,
                Timestamp.from(now.minusSeconds(120)), Timestamp.from(now.minusSeconds(60)));
        jdbc.update("""
                INSERT INTO sessions.oidc_authorization_request(
                    state_hash, browser_transaction_hash, request_ciphertext, created_at, expires_at
                ) VALUES (?, ?, ?, ?, ?)
                """, liveState, hash(57), encryptedRequest,
                Timestamp.from(now.minusSeconds(30)), Timestamp.from(now.plusSeconds(60)));

        assertEquals(1, maintenance.purgeExpiredOidcAuthorizationRequests(now, 10));
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM sessions.oidc_authorization_request WHERE state_hash = ?",
                Integer.class, expiredState));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM sessions.oidc_authorization_request WHERE state_hash = ?",
                Integer.class, liveState));
    }

    private static BrowserSessionRecord session(UUID id, byte[] hash, Instant now) {
        return new BrowserSessionRecord(id, hash, null, 0, now, now, now.plusSeconds(3600), null);
    }

    @Test
    void rotatesAccountCiphertextsAndPersistsTheNewKeyIdentifier() {
        Instant now = Instant.now();
        UUID sessionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        repository.create(session(sessionId, hash(58), now));
        AccountSessionRecord retiredKeyAccount = new AccountSessionRecord(
                accountId, sessionId, "https://issuer.example/realm", "subject-" + accountId,
                "eop-bff", "realm",
                ENCRYPTED_ACCESS, ENCRYPTED_REFRESH, "test-key-v0",
                now.plusSeconds(300), now.plusSeconds(1800), now, now, null);
        assertTrue(repository.addAccount(retiredKeyAccount, now));

        var candidate = repository.findNextAccountForTokenKeyRotation("test-key-v1", now).orElseThrow();

        assertTrue(repository.rotateAccountTokenCiphertexts(
                candidate.accountSessionId(), candidate.rowVersion(),
                new byte[] { 31, 32, 33 }, new byte[] { 41, 42, 43 },
                "test-key-v1", now.plusSeconds(1)));
        assertEquals(0, repository.countAccountsUsingEncryptionKey("test-key-v0"));
        assertEquals(1, repository.countAccountsUsingEncryptionKey("test-key-v1"));
    }

    private static AccountSessionRecord account(UUID id, UUID sessionId, Instant now) {
        return new AccountSessionRecord(id, sessionId,
                "https://issuer.example/realm", "subject-" + id, "eop-bff", "realm",
                ENCRYPTED_ACCESS, ENCRYPTED_REFRESH, "test-key-v1",
                now.plusSeconds(300), now.plusSeconds(1800), now, now);
    }

    private static byte[] hash(int marker) {
        byte[] value = new byte[32];
        value[0] = (byte) marker;
        return value;
    }
}