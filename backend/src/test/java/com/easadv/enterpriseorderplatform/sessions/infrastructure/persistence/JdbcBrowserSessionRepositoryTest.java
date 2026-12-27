package com.easadv.enterpriseorderplatform.sessions.infrastructure.persistence;

import com.easadv.enterpriseorderplatform.EnterpriseOrderPlatformApplication;
import com.easadv.enterpriseorderplatform.sessions.application.contract.AccountSessionRecord;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRecord;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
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
        registry.add("app.bff.token-encryption-key",
                () -> "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=");
    }

    @Autowired
    private BrowserSessionRepository repository;

    @Test
    void persistsOpaqueSessionAndOnlyFindsItWhileValid() {
        Instant now = Instant.now();
        UUID sessionId = UUID.randomUUID();
        byte[] cookieHash = new byte[32];
        cookieHash[0] = 42;
        repository.create(session(sessionId, cookieHash, now));

        BrowserSessionRecord found = repository.findActiveByCookieHash(cookieHash, now)
                .orElseThrow();

        assertEquals(sessionId, found.id());
        assertArrayEquals(cookieHash, found.cookieHash());
        assertEquals(0, found.contextVersion());
        assertTrue(repository.findActiveByCookieHash(cookieHash, now.plusSeconds(7200)).isEmpty());
        assertTrue(repository.revoke(sessionId, now.plusSeconds(1)));
        assertTrue(repository.findActiveByCookieHash(cookieHash, now.plusSeconds(2)).isEmpty());
        assertFalse(repository.revoke(sessionId, now.plusSeconds(3)));
    }

    @Test
    void switchesOnlyOwnedActiveAccountUsingExpectedContextVersion() {
        Instant now = Instant.now();
        UUID sessionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        repository.create(session(sessionId, hash(1), now));
        repository.addAccount(account(accountId, sessionId, now));

        assertTrue(repository.selectActiveAccount(sessionId, accountId, 0, now.plusSeconds(1)));
        assertFalse(repository.selectActiveAccount(sessionId, accountId, 0, now.plusSeconds(2)));
        assertFalse(repository.selectActiveAccount(
                UUID.randomUUID(), accountId, 1, now.plusSeconds(2)));

        BrowserSessionRecord selected = repository.findActiveByCookieHash(hash(1), now.plusSeconds(2))
                .orElseThrow();
        assertEquals(accountId, selected.activeAccountId());
        assertEquals(1, selected.contextVersion());

        assertTrue(repository.revoke(sessionId, now.plusSeconds(3)));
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
        repository.addAccount(account(accountId, ownerSession, now));

        assertFalse(repository.selectActiveAccount(otherSession, accountId, 0, now.plusSeconds(1)));
        assertNull(repository.findActiveByCookieHash(hash(3), now.plusSeconds(1))
                .orElseThrow().activeAccountId());
    }

    @Test
    void concurrentAccountSelectionsWithSameContextVersionHaveExactlyOneWinner() throws Exception {
        Instant now = Instant.now();
        UUID sessionId = UUID.randomUUID();
        UUID firstAccountId = UUID.randomUUID();
        UUID secondAccountId = UUID.randomUUID();
        byte[] cookieHash = hash(4);

        repository.create(session(sessionId, cookieHash, now));
        repository.addAccount(account(firstAccountId, sessionId, now));
        repository.addAccount(account(secondAccountId, sessionId, now));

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

    private static BrowserSessionRecord session(UUID id, byte[] hash, Instant now) {
        return new BrowserSessionRecord(id, hash, null, 0, now, now, now.plusSeconds(3600), null);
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