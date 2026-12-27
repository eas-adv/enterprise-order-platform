package com.easadv.enterpriseorderplatform.security;

import com.easadv.enterpriseorderplatform.sessions.application.BrowserSessionApplicationService;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRecord;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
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

    BffSessionCookieAuthenticationFilter(
            BffSessionCookieCodec cookieCodec,
            BrowserSessionApplicationService sessions
    ) {
        this.cookieCodec = cookieCodec;
        this.sessions = sessions;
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
                Optional<BrowserSessionRecord> active = sessions.findActiveBrowserSession(
                        hash, Instant.now()
                );
                active.filter(session -> session.activeAccountId() != null && session.contextVersion() > 0)
                        .ifPresent(session -> SecurityContextHolder.getContext().setAuthentication(
                                UsernamePasswordAuthenticationToken.authenticated(
                                        new BrowserSessionPrincipal(
                                                session.id(),
                                                session.activeAccountId(),
                                                session.contextVersion()
                                        ),
                                        null,
                                        List.of()
                                )
                        ));
            } finally {
                Arrays.fill(hash, (byte) 0);
            }
        }

        filterChain.doFilter(request, response);
    }
}