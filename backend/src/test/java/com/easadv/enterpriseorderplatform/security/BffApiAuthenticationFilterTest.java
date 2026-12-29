package com.easadv.enterpriseorderplatform.security;

import com.easadv.enterpriseorderplatform.sessions.application.AccountSessionTokenRefreshService;
import com.easadv.enterpriseorderplatform.sessions.application.BrowserSessionApplicationService;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRecord;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BffApiAuthenticationFilterTest {

    private static final String COOKIE_NAME = "__Host-eop_bff_session";
    private static final Instant NOW = Instant.parse("2026-12-28T12:00:00Z");

    @Test
    void injectsOnlyServerDecryptedTokenAndRequiresTheCurrentContextVersion() throws Exception {
        BrowserSessionApplicationService sessions = mock(BrowserSessionApplicationService.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<AccountSessionTokenRefreshService> refreshers = mock(ObjectProvider.class);
        when(refreshers.getIfAvailable()).thenReturn(null);

        UUID browserId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        BrowserSessionRecord session = new BrowserSessionRecord(
                browserId, new byte[32], accountId, 4, NOW, NOW, NOW.plusSeconds(600), null);
        when(sessions.findActiveBrowserSession(any(byte[].class), any(Instant.class)))
                .thenReturn(Optional.of(session));
        when(sessions.resolveActiveAccessToken(any(byte[].class), eq(4L), any(Instant.class)))
                .thenReturn(Optional.of("server-only-access-token"));

        BffSessionCookieCodec codec = new BffSessionCookieCodec(COOKIE_NAME, true);
        BffApiAuthenticationFilter filter = new BffApiAuthenticationFilter(codec, sessions, refreshers);
        MockHttpServletRequest request = apiRequest(4);
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<HttpServletRequest> forwarded = new AtomicReference<>();
        FilterChain chain = (forwardedRequest, ignoredResponse) ->
                forwarded.set((HttpServletRequest) forwardedRequest);

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        assertEquals("Bearer server-only-access-token", forwarded.get().getHeader("Authorization"));
        assertNull(request.getHeader("Authorization"));
        verify(sessions).resolveActiveAccessToken(any(byte[].class), eq(4L), any(Instant.class));
    }

    @Test
    void rejectsStaleContextBeforeDecryptingAnyToken() throws Exception {
        BrowserSessionApplicationService sessions = mock(BrowserSessionApplicationService.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<AccountSessionTokenRefreshService> refreshers = mock(ObjectProvider.class);
        when(refreshers.getIfAvailable()).thenReturn(null);

        BrowserSessionRecord session = new BrowserSessionRecord(
                UUID.randomUUID(), new byte[32], UUID.randomUUID(), 5, NOW, NOW, NOW.plusSeconds(600), null);
        when(sessions.findActiveBrowserSession(any(byte[].class), any(Instant.class)))
                .thenReturn(Optional.of(session));

        BffApiAuthenticationFilter filter = new BffApiAuthenticationFilter(
                new BffSessionCookieCodec(COOKIE_NAME, true), sessions, refreshers);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(apiRequest(4), response, (request, ignored) -> {
            throw new AssertionError("A stale context must not reach the API");
        });

        assertEquals(409, response.getStatus());
        verify(sessions, never()).resolveActiveAccessToken(any(byte[].class), anyLong(), any(Instant.class));
    }

    @Test
    void rejectsBrowserSuppliedBearerTokensInBffMode() throws Exception {
        BrowserSessionApplicationService sessions = mock(BrowserSessionApplicationService.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<AccountSessionTokenRefreshService> refreshers = mock(ObjectProvider.class);
        BffApiAuthenticationFilter filter = new BffApiAuthenticationFilter(
                new BffSessionCookieCodec(COOKIE_NAME, true), sessions, refreshers);
        MockHttpServletRequest request = apiRequest(4);
        request.addHeader("Authorization", "Bearer browser-token");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (forwarded, ignored) -> {
            throw new AssertionError("Browser bearer tokens must not reach the API");
        });

        assertEquals(400, response.getStatus());
        verify(sessions, never()).findActiveBrowserSession(any(byte[].class), any(Instant.class));
    }

    private static MockHttpServletRequest apiRequest(long version) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setServletPath("/api/orders");
        request.setMethod("GET");
        request.addHeader(BffApiAuthenticationFilter.CONTEXT_VERSION_HEADER, Long.toString(version));
        String cookieValue = Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[32]);
        request.setCookies(new Cookie(COOKIE_NAME, cookieValue));
        return request;
    }
}
