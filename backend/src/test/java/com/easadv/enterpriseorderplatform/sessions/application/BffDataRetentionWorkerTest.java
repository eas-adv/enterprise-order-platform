package com.easadv.enterpriseorderplatform.sessions.application;

import com.easadv.enterpriseorderplatform.sessions.application.contract.BffMaintenanceRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.mockito.Mockito.*;

class BffDataRetentionWorkerTest {

    private static final Instant NOW = Instant.parse("2026-12-28T12:00:00Z");

    @Test
    void queuesExpiredSessionsForProviderRevocationOnlyWhenBothProviderFeaturesAreEnabled() {
        BffMaintenanceRepository repository = mock(BffMaintenanceRepository.class);
        when(repository.purgeExpiredOidcAuthorizationRequests(NOW, 20)).thenReturn(1);
        when(repository.expireBrowserSessions(NOW, 20, true)).thenReturn(2);
        when(repository.purgeRevokedBrowserSessionsWithoutAccounts(20)).thenReturn(3);

        worker(repository, 20, true, true).cleanupExpiredData();

        verify(repository).expireBrowserSessions(NOW, 20, true);
        verify(repository).purgeExpiredOidcAuthorizationRequests(NOW, 20);
        verify(repository).purgeRevokedBrowserSessionsWithoutAccounts(20);
    }

    @Test
    void deletesLocalExpiredSessionsWhenProviderRevocationIsUnavailable() {
        BffMaintenanceRepository repository = mock(BffMaintenanceRepository.class);
        when(repository.expireBrowserSessions(NOW, 20, false)).thenReturn(1);

        worker(repository, 20, false, true).cleanupExpiredData();

        verify(repository).expireBrowserSessions(NOW, 20, false);
    }

    private static BffDataRetentionWorker worker(
            BffMaintenanceRepository repository,
            int batchSize,
            boolean oauth2ClientEnabled,
            boolean providerRevocationEnabled
    ) {
        return new BffDataRetentionWorker(
                repository,
                Clock.fixed(NOW, ZoneOffset.UTC),
                batchSize,
                oauth2ClientEnabled,
                providerRevocationEnabled);
    }
}
