package com.easadv.enterpriseorderplatform.sessions.application;

import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRecord;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Applies immediate local invalidation for account and browser-session lifecycle operations.
 * When exact provider revocation is enabled, account cleanup is queued for a leased worker;
 * otherwise global logout deletes local encrypted token material immediately.
 */
@Service
@ConditionalOnProperty(prefix = "app.bff", name = "enabled", havingValue = "true")
public class BrowserAccountLifecycleService {

    private final BrowserSessionRepository repository;
    private final boolean oauth2ClientEnabled;
    private final boolean providerRevocationEnabled;

    public BrowserAccountLifecycleService(
            BrowserSessionRepository repository,
            @Value("${app.bff.oauth2-client.enabled:false}") boolean oauth2ClientEnabled,
            @Value("${app.bff.provider-revocation.enabled:false}") boolean providerRevocationEnabled
    ) {
        this.repository = repository;
        this.oauth2ClientEnabled = oauth2ClientEnabled;
        this.providerRevocationEnabled = providerRevocationEnabled;
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public boolean removeAccount(byte[] cookieHash, UUID accountSessionId, long expectedContextVersion, Instant now) {
        validate(cookieHash, now);
        if (accountSessionId == null || expectedContextVersion < 1) {
            throw new IllegalArgumentException("Account session id and expected context version are required");
        }
        Optional<BrowserSessionRecord> session = repository.findForAccountEnrollment(cookieHash, now);
        if (session.isEmpty()) {
            return false;
        }
        if (session.orElseThrow().contextVersion() != expectedContextVersion) {
            throw new StaleBrowserSessionContextException("The browser account context changed");
        }
        if (!oauth2ClientEnabled || !providerRevocationEnabled) {
            throw new ProviderRevocationUnavailableException(
                    "Targeted provider-session revocation is not enabled");
        }
        boolean marked = repository.markAccountRevocationPending(
                session.orElseThrow().id(), accountSessionId, expectedContextVersion, now);
        if (marked) return true;
        Optional<BrowserSessionRecord> current = repository.findForAccountEnrollment(cookieHash, now);
        if (current.isPresent() && current.orElseThrow().contextVersion() != expectedContextVersion) {
            throw new StaleBrowserSessionContextException("The browser account context changed");
        }
        return false;
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public boolean logoutAll(byte[] cookieHash, Instant now) {
        validate(cookieHash, now);
        Optional<BrowserSessionRecord> session = repository.findForAccountEnrollment(cookieHash, now);
        if (session.isEmpty()) return false;
        UUID browserSessionId = session.orElseThrow().id();
        if (oauth2ClientEnabled && providerRevocationEnabled) {
            return repository.revokeBrowserSessionAndMarkAccountsPending(browserSessionId, now);
        }
        // Provider cleanup is not enabled: invalidate the local session and erase its
        // encrypted credentials immediately instead of leaving permanent pending rows.
        return repository.revokeBrowserSessionLocally(browserSessionId, now);
    }

    private static void validate(byte[] cookieHash, Instant now) {
        if (cookieHash == null || cookieHash.length != 32 || now == null) {
            throw new IllegalArgumentException("A SHA-256 browser cookie hash and current time are required");
        }
    }

    public static final class StaleBrowserSessionContextException extends RuntimeException {
        public StaleBrowserSessionContextException(String message) {
            super(message);
        }
    }

    public static final class ProviderRevocationUnavailableException extends RuntimeException {
        public ProviderRevocationUnavailableException(String message) {
            super(message);
        }
    }
}
