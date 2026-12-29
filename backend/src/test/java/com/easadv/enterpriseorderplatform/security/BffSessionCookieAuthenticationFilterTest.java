package com.easadv.enterpriseorderplatform.security;

import com.easadv.enterpriseorderplatform.sessions.application.AccountSessionTokenRefreshService;
import com.easadv.enterpriseorderplatform.sessions.application.BrowserSessionApplicationService;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRecord;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class BffSessionCookieAuthenticationFilterTest {

    private static final Instant NOW = Instant.parse("2026-12-28T10:00:00Z");
    private static final String COOKIE_NAME = "EOP_BFF_SESSION_TEST";
    private static final String COOKIE_VALUE = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void refreshesTheSelectedAccountBeforeAuthenticatingTheBrowserSession() throws Exception {
        BrowserSessionApplicationService sessions = mock(BrowserSessionApplicationService.class);
        AccountSessionTokenRefreshService refresher = mock(AccountSessionTokenRefreshService.class);
        ObjectProvider<AccountSessionTokenRefreshService> providers = provider(refresher);
        BrowserSessionRecord record = sessionRecord(3);
        when(sessions.findActiveBrowserSession(any(byte[].class), any(Instant.class)))
                .thenReturn(Optional.of(record));
        when(refresher.refreshIfExpiring(eq(record.activeAccountId()), any(Instant.class)))
                .thenReturn(AccountSessionTokenRefreshService.Result.REFRESHED);

        BffSessionCookieAuthenticationFilter filter = new BffSessionCookieAuthenticationFilter(
                new BffSessionCookieCodec(COOKIE_NAME, false), sessions, providers);
        MockHttpServletRequest request = request();
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean chainInvoked = new AtomicBoolean();

        filter.doFilter(request, response, chain(chainInvoked));

        assertThat(chainInvoked).isTrue();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication().getPrincipal())
                .isEqualTo(new BrowserSessionPrincipal(record.id(), record.activeAccountId(), 3));
        verify(refresher).refreshIfExpiring(eq(record.activeAccountId()), any(Instant.class));
        verify(sessions, times(2)).findActiveBrowserSession(any(byte[].class), any(Instant.class));
    }

    @Test
    void accountEnrollmentCanStartWithoutRefreshingTheCurrentlySelectedAccount() throws Exception {
        BrowserSessionApplicationService sessions = mock(BrowserSessionApplicationService.class);
        AccountSessionTokenRefreshService refresher = mock(AccountSessionTokenRefreshService.class);
        BrowserSessionRecord record = sessionRecord(3);
        when(sessions.findActiveBrowserSession(any(byte[].class), any(Instant.class)))
                .thenReturn(Optional.of(record));

        BffSessionCookieAuthenticationFilter filter = new BffSessionCookieAuthenticationFilter(
                new BffSessionCookieCodec(COOKIE_NAME, false), sessions, provider(refresher));
        MockHttpServletRequest request = request();
        request.setServletPath("/bff/accounts/authorize");
        AtomicBoolean chainInvoked = new AtomicBoolean();

        filter.doFilter(request, new MockHttpServletResponse(), chain(chainInvoked));

        assertThat(chainInvoked).isTrue();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        verifyNoInteractions(refresher);
    }

    @Test
    void accountRemovalCanProceedWithoutRefreshingTheCurrentlySelectedAccount() throws Exception {
        BrowserSessionApplicationService sessions = mock(BrowserSessionApplicationService.class);
        AccountSessionTokenRefreshService refresher = mock(AccountSessionTokenRefreshService.class);
        BrowserSessionRecord record = sessionRecord(3);
        when(sessions.findActiveBrowserSession(any(byte[].class), any(Instant.class)))
                .thenReturn(Optional.of(record));

        BffSessionCookieAuthenticationFilter filter = new BffSessionCookieAuthenticationFilter(
                new BffSessionCookieCodec(COOKIE_NAME, false), sessions, provider(refresher));
        MockHttpServletRequest request = request();
        request.setMethod("DELETE");
        request.setServletPath("/bff/accounts/" + UUID.randomUUID());
        AtomicBoolean chainInvoked = new AtomicBoolean();

        filter.doFilter(request, new MockHttpServletResponse(), chain(chainInvoked));

        assertThat(chainInvoked).isTrue();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        verifyNoInteractions(refresher);
    }

    @Test
    void doesNotAuthenticateAContextThatChangedDuringTokenRefresh() throws Exception {
        BrowserSessionApplicationService sessions = mock(BrowserSessionApplicationService.class);
        AccountSessionTokenRefreshService refresher = mock(AccountSessionTokenRefreshService.class);
        BrowserSessionRecord initial = sessionRecord(3);
        BrowserSessionRecord changed = new BrowserSessionRecord(
                initial.id(), initial.cookieHash(), initial.activeAccountId(), 4,
                initial.createdAt(), initial.lastSeenAt(), initial.expiresAt(), null);
        when(sessions.findActiveBrowserSession(any(byte[].class), any(Instant.class)))
                .thenReturn(Optional.of(initial), Optional.of(changed));
        when(refresher.refreshIfExpiring(eq(initial.activeAccountId()), any(Instant.class)))
                .thenReturn(AccountSessionTokenRefreshService.Result.REFRESHED);

        BffSessionCookieAuthenticationFilter filter = new BffSessionCookieAuthenticationFilter(
                new BffSessionCookieCodec(COOKIE_NAME, false), sessions, provider(refresher));
        AtomicBoolean chainInvoked = new AtomicBoolean();

        filter.doFilter(request(), new MockHttpServletResponse(), chain(chainInvoked));

        assertThat(chainInvoked).isTrue();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void returnsServiceUnavailableWhenAnotherRequestOwnsTheRefreshLease() throws Exception {
        BrowserSessionApplicationService sessions = mock(BrowserSessionApplicationService.class);
        AccountSessionTokenRefreshService refresher = mock(AccountSessionTokenRefreshService.class);
        BrowserSessionRecord record = sessionRecord(3);
        when(sessions.findActiveBrowserSession(any(byte[].class), any(Instant.class)))
                .thenReturn(Optional.of(record));
        when(refresher.refreshIfExpiring(eq(record.activeAccountId()), any(Instant.class)))
                .thenReturn(AccountSessionTokenRefreshService.Result.LEASE_NOT_ACQUIRED);

        BffSessionCookieAuthenticationFilter filter = new BffSessionCookieAuthenticationFilter(
                new BffSessionCookieCodec(COOKIE_NAME, false), sessions, provider(refresher));
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean chainInvoked = new AtomicBoolean();

        filter.doFilter(request(), response, chain(chainInvoked));

        assertThat(response.getStatus()).isEqualTo(503);
        assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
        assertThat(response.getHeader("Retry-After")).isEqualTo("1");
        assertThat(chainInvoked).isFalse();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void returnsPersistedCooldownAsRetryAfterWithoutAuthenticatingTheSession() throws Exception {
        BrowserSessionApplicationService sessions = mock(BrowserSessionApplicationService.class);
        AccountSessionTokenRefreshService refresher = mock(AccountSessionTokenRefreshService.class);
        BrowserSessionRecord record = sessionRecord(3);
        when(sessions.findActiveBrowserSession(any(byte[].class), any(Instant.class)))
                .thenReturn(Optional.of(record));
        when(refresher.refreshIfExpiring(eq(record.activeAccountId()), any(Instant.class)))
                .thenReturn(AccountSessionTokenRefreshService.Result.PROVIDER_COOLDOWN);
        when(refresher.retryAfterSeconds(eq(record.activeAccountId()), any(Instant.class)))
                .thenReturn(75L);

        BffSessionCookieAuthenticationFilter filter = new BffSessionCookieAuthenticationFilter(
                new BffSessionCookieCodec(COOKIE_NAME, false), sessions, provider(refresher));
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean chainInvoked = new AtomicBoolean();

        filter.doFilter(request(), response, chain(chainInvoked));

        assertThat(response.getStatus()).isEqualTo(503);
        assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
        assertThat(response.getHeader("Retry-After")).isEqualTo("75");
        assertThat(chainInvoked).isFalse();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    private static ObjectProvider<AccountSessionTokenRefreshService> provider(
            AccountSessionTokenRefreshService refresher
    ) {
        @SuppressWarnings("unchecked")
        ObjectProvider<AccountSessionTokenRefreshService> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(refresher);
        return provider;
    }

    private static MockHttpServletRequest request() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new jakarta.servlet.http.Cookie(COOKIE_NAME, COOKIE_VALUE));
        return request;
    }

    private static FilterChain chain(AtomicBoolean invoked) {
        return (request, response) -> invoked.set(true);
    }

    private static BrowserSessionRecord sessionRecord(long contextVersion) {
        Instant created = NOW.minusSeconds(60);
        return new BrowserSessionRecord(
                java.util.UUID.randomUUID(), new byte[32], java.util.UUID.randomUUID(),
                contextVersion, created, NOW, NOW.plusSeconds(3600), null);
    }
}
