package com.easadv.enterpriseorderplatform.sessions.application;

import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRecord;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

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

        assertThatThrownBy(() -> service.removeAccount(cookieHash, UUID.randomUUID(), now))
                .isInstanceOf(BrowserAccountLifecycleService.ProviderRevocationUnavailableException.class);
        verify(repository, never()).markAccountRevocationPending(any(), any(), any());
    }

    @Test
    void globalLogoutAlwaysRevokesTheLocalBrowserSessionAndQueuesProviderCleanup() {
        BrowserSessionRepository repository = mock(BrowserSessionRepository.class);
        BrowserAccountLifecycleService service = new BrowserAccountLifecycleService(repository, true, false);
        Instant now = Instant.now();
        byte[] cookieHash = new byte[32];
        UUID sessionId = UUID.randomUUID();
        when(repository.findForAccountEnrollment(any(byte[].class), any(Instant.class)))
                .thenReturn(Optional.of(new BrowserSessionRecord(
                        sessionId, cookieHash, null, 2, now.minusSeconds(30),
                        now.minusSeconds(10), now.plusSeconds(3600), null)));
        when(repository.revokeBrowserSessionAndMarkAccountsPending(eq(sessionId), eq(now))).thenReturn(true);

        boolean revoked = service.logoutAll(cookieHash, now);

        org.assertj.core.api.Assertions.assertThat(revoked).isTrue();
        verify(repository).revokeBrowserSessionAndMarkAccountsPending(sessionId, now);
    }
}
