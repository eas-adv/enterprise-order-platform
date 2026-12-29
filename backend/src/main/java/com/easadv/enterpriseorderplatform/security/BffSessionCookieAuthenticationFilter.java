package com.easadv.enterpriseorderplatform.security;

import com.easadv.enterpriseorderplatform.sessions.application.AccountSessionTokenRefreshService;
import com.easadv.enterpriseorderplatform.sessions.application.BrowserSessionApplicationService;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRecord;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Resolves the opaque browser cookie to an active server-side BFF session.
 * No raw cookie, token, or provider claim is placed in the SecurityContext.
 */
final class BffSessionCookieAuthenticationFilter extends OncePerRequestFilter {

    private final BffSessionCookieCodec cookieCodec;
    private final BrowserSessionApplicationService sessions;
    private final ObjectProvider<AccountSessionTokenRefreshService> tokenRefreshServices;

    BffSessionCookieAuthenticationFilter(
            BffSessionCookieCodec cookieCodec,
            BrowserSessionApplicationService sessions,
            ObjectProvider<AccountSessionTokenRefreshService> tokenRefreshServices
    ) {
        this.cookieCodec = cookieCodec;
        this.sessions = sessions;
        this.tokenRefreshServices = tokenRefreshServices;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        Optional<byte[]> cookieHash = cookieCodec.hashFrom(request);
        if (cookieHash.isPresent()
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            byte[] hash = cookieHash.get();
            try {
                Instant now = Instant.now();
                Optional<BrowserSessionRecord> active = sessions.findActiveBrowserSession(hash, now);
                if (active.isPresent()
                        && active.get().activeAccountId() != null
                        && active.get().contextVersion() > 0) {
                    BrowserSessionRecord resolved = active.get();
                    AccountSessionTokenRefreshService refresher = tokenRefreshServices.getIfAvailable();
                    boolean sessionManagementRequest = isSessionManagementRequest(request);
                    if (refresher != null && !sessionManagementRequest) {
                        AccountSessionTokenRefreshService.Result result;
                        try {
                            result = refresher.refreshIfExpiring(resolved.activeAccountId(), now);
                        } catch (RuntimeException exception) {
                            unavailable(response, 1);
                            return;
                        }

                        if (result == AccountSessionTokenRefreshService.Result.LEASE_NOT_ACQUIRED
                                || result == AccountSessionTokenRefreshService.Result.STALE_LEASE) {
                            unavailable(response, 1);
                            return;
                        }
                        if (result == AccountSessionTokenRefreshService.Result.PROVIDER_REJECTED
                                || result == AccountSessionTokenRefreshService.Result.PROVIDER_COOLDOWN) {
                            unavailable(response, refresher.retryAfterSeconds(
                                    resolved.activeAccountId(), Instant.now()));
                            return;
                        }
                        if (result == AccountSessionTokenRefreshService.Result.SESSION_NOT_ACTIVE
                                || result == AccountSessionTokenRefreshService.Result.REAUTHENTICATION_REQUIRED) {
                            filterChain.doFilter(request, response);
                            return;
                        }

                        Optional<BrowserSessionRecord> current =
                                sessions.findActiveBrowserSession(hash, Instant.now());
                        if (current.isEmpty()
                                || !current.get().id().equals(resolved.id())
                                || !current.get().activeAccountId().equals(resolved.activeAccountId())
                                || current.get().contextVersion() != resolved.contextVersion()) {
                            filterChain.doFilter(request, response);
                            return;
                        }
                        resolved = current.get();
                    }

                    SecurityContextHolder.getContext().setAuthentication(
                            UsernamePasswordAuthenticationToken.authenticated(
                                    new BrowserSessionPrincipal(
                                            resolved.id(),
                                            resolved.activeAccountId(),
                                            resolved.contextVersion()
                                    ),
                                    null,
                                    List.of()
                            )
                    );
                }
            } finally {
                Arrays.fill(hash, (byte) 0);
            }
        }

        filterChain.doFilter(request, response);
    }

    private static boolean isSessionManagementRequest(HttpServletRequest request) {
        String path = request.getServletPath();
        return "/bff/csrf".equals(path)
                || "/bff/session".equals(path)
                || "/bff/accounts/authorize".equals(path)
                || "/bff/accounts/select".equals(path)
                || (request.getMethod().equalsIgnoreCase("DELETE") && path.startsWith("/bff/accounts/"))
                || "/bff/logout".equals(path);
    }

    private static void unavailable(HttpServletResponse response, long retryAfterSeconds) {
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("Retry-After", Long.toString(Math.max(1, retryAfterSeconds)));
        response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
    }
}