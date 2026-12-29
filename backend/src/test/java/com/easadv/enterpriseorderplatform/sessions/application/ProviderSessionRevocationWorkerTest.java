package com.easadv.enterpriseorderplatform.sessions.application;

import com.easadv.enterpriseorderplatform.sessions.application.contract.AccountSessionRevocationTask;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRepository;
import com.easadv.enterpriseorderplatform.sessions.application.contract.ProviderSessionRevoker;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ProviderSessionRevocationWorkerTest {

    private static final Instant NOW = Instant.parse("2026-12-28T12:00:00Z");

    @Test
    void providerSuccessDeletesTheAccountRowOnlyAfterRevocationCompletes() {
        BrowserSessionRepository repository = mock(BrowserSessionRepository.class);
        ProviderSessionRevoker revoker = mock(ProviderSessionRevoker.class);
        AccountSessionRevocationTask task = task();
        when(repository.claimNextAccountRevocation(any(UUID.class), any(Instant.class), any(Instant.class)))
                .thenReturn(Optional.of(task), Optional.empty());
        when(repository.completeAccountRevocation(eq(task), any(Instant.class))).thenReturn(true);
        worker(repository, revoker).processPendingRevocations();
        verify(revoker).revoke(task);
        verify(repository).completeAccountRevocation(eq(task), any(Instant.class));
        verify(repository, never()).deferAccountRevocation(any(), any());
    }

    @Test
    void providerFailureKeepsTheAccountPendingAndSchedulesRetry() {
        BrowserSessionRepository repository = mock(BrowserSessionRepository.class);
        ProviderSessionRevoker revoker = mock(ProviderSessionRevoker.class);
        AccountSessionRevocationTask task = task();
        when(repository.claimNextAccountRevocation(any(UUID.class), any(Instant.class), any(Instant.class)))
                .thenReturn(Optional.of(task), Optional.empty());
        doThrow(new IllegalStateException("provider unavailable")).when(revoker).revoke(task);
        when(repository.deferAccountRevocation(eq(task), any(Instant.class))).thenReturn(true);
        worker(repository, revoker).processPendingRevocations();
        verify(repository).deferAccountRevocation(eq(task), any(Instant.class));
        verify(repository, never()).completeAccountRevocation(any(), any());
    }

    private static ProviderSessionRevocationWorker worker(
            BrowserSessionRepository repository, ProviderSessionRevoker revoker) {
        return new ProviderSessionRevocationWorker(
                repository, revoker, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static AccountSessionRevocationTask task() {
        return new AccountSessionRevocationTask(
                UUID.randomUUID(), UUID.randomUUID(), "https://issuer.example/realms/staff",
                UUID.randomUUID().toString(), "staff-bff", "staff",
                UUID.randomUUID().toString(), UUID.randomUUID(), 2);
    }
}
