package com.easadv.enterpriseorderplatform.sessions.application;

import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRecord;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BrowserAccountLifecycleServiceTest {

    @Test
    void accountRemovalFailsClosedWhenProviderRevocationIsNotEnabled() {
        BrowserSessionRepository repository = mock(BrowserSessionRepository.class);
        BrowserAccountLifecycleService service = new BrowserAccountLifecycleService(repository, true, false);
        Instant now = Instant.now();
        byte[] cookieHash = new byte[32];
        UUID sessionId = UUID.randomUUID();
        when(repository.findForAccountEnrollment(any(byte[].class), any(Instant.class)))
                .thenReturn(Optional.of(new BrowserSessionRecord(
                        sessionId, cookieHash, null, 2, now.minusSeconds(30),
                        now.minusSeconds(10), now.plusSeconds(3600), null)));

        assertThatThrownBy(() -> service.removeAccount(cookieHash, UUID.randomUUID(), 2L, now))
                .isInstanceOf(BrowserAccountLifecycleService.ProviderRevocationUnavailableException.class);
        verify(repository, never()).markAccountRevocationPending(any(), any(), anyLong(), any());
    }

    @Test
    void accountRemovalRejectsAStaleContextVersionBeforeQueueingRevocation() {
        BrowserSessionRepository repository = mock(BrowserSessionRepository.class);
        BrowserAccountLifecycleService service = new BrowserAccountLifecycleService(repository, true, true);
        Instant now = Instant.now();
        byte[] cookieHash = new byte[32];
        UUID browserSessionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        when(repository.findForAccountEnrollment(cookieHash, now)).thenReturn(Optional.of(
                new BrowserSessionRecord(browserSessionId, cookieHash, accountId, 3,
                        now.minusSeconds(60), now, now.plusSeconds(3600), null)));

        assertThatThrownBy(() -> service.removeAccount(cookieHash, accountId, 2, now))
                .isInstanceOf(BrowserAccountLifecycleService.StaleBrowserSessionContextException.class);

        verify(repository, never()).markAccountRevocationPending(any(), any(), anyLong(), any());
    }

    @Test
    void globalLogoutDeletesLocalCredentialsWhenProviderRevocationIsDisabled() {
        BrowserSessionRepository repository = mock(BrowserSessionRepository.class);
        BrowserAccountLifecycleService service = new BrowserAccountLifecycleService(repository, true, false);
        Instant now = Instant.now();
        byte[] cookieHash = new byte[32];
        UUID sessionId = UUID.randomUUID();
        when(repository.findForAccountEnrollment(any(byte[].class), any(Instant.class)))
                .thenReturn(Optional.of(new BrowserSessionRecord(
                        sessionId, cookieHash, null, 2, now.minusSeconds(30),
                        now.minusSeconds(10), now.plusSeconds(3600), null)));
        when(repository.revokeBrowserSessionLocally(eq(sessionId), eq(now))).thenReturn(true);

        boolean revoked = service.logoutAll(cookieHash, now);

        assertThat(revoked).isTrue();
        verify(repository).revokeBrowserSessionLocally(sessionId, now);
        verify(repository, never()).revokeBrowserSessionAndMarkAccountsPending(any(), any());
    }
    @Test
    void globalLogoutQueuesProviderCleanupWhenBothProviderFeaturesAreEnabled() {
        BrowserSessionRepository repository = mock(BrowserSessionRepository.class);
        BrowserAccountLifecycleService service = new BrowserAccountLifecycleService(repository, true, true);
        Instant now = Instant.now();
        byte[] cookieHash = new byte[32];
        UUID sessionId = UUID.randomUUID();
        when(repository.findForAccountEnrollment(any(byte[].class), any(Instant.class)))
                .thenReturn(Optional.of(new BrowserSessionRecord(
                        sessionId, cookieHash, null, 2, now.minusSeconds(30),
                        now.minusSeconds(10), now.plusSeconds(3600), null)));
        when(repository.revokeBrowserSessionAndMarkAccountsPending(eq(sessionId), eq(now))).thenReturn(true);

        assertThat(service.logoutAll(cookieHash, now)).isTrue();

        verify(repository).revokeBrowserSessionAndMarkAccountsPending(sessionId, now);
        verify(repository, never()).revokeBrowserSessionLocally(any(), any());
    }


}
