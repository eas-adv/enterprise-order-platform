package com.easadv.enterpriseorderplatform.security;

import com.easadv.enterpriseorderplatform.sessions.application.AccountSessionTokenRefreshService;
import com.easadv.enterpriseorderplatform.sessions.application.BrowserSessionApplicationService;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRecord;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Optional;

/**
 * Bridges the opaque browser cookie to the existing JWT resource-server chain.
 * The access token is decrypted only on the server and is never returned to the browser.
 */
final class BffApiAuthenticationFilter extends OncePerRequestFilter {

    private static final int HTTP_PRECONDITION_REQUIRED = 428;

    static final String CONTEXT_VERSION_HEADER = "X-EOP-Context-Version";

    private final BffSessionCookieCodec cookieCodec;
    private final BrowserSessionApplicationService sessions;
    private final ObjectProvider<AccountSessionTokenRefreshService> tokenRefreshServices;

    BffApiAuthenticationFilter(
            BffSessionCookieCodec cookieCodec,
            BrowserSessionApplicationService sessions,
            ObjectProvider<AccountSessionTokenRefreshService> tokenRefreshServices
    ) {
        this.cookieCodec = cookieCodec;
        this.sessions = sessions;
        this.tokenRefreshServices = tokenRefreshServices;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return !("/api".equals(path) || path.startsWith("/api/"));
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        response.setHeader("Cache-Control", "no-store");

        // In BFF mode a browser-supplied bearer token is never accepted.
        if (request.getHeader("Authorization") != null) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST,
                    "Browser bearer tokens are not accepted by the BFF API");
            return;
        }

        String rawVersion = request.getHeader(CONTEXT_VERSION_HEADER);
        if (rawVersion == null || rawVersion.isBlank()) {
            response.sendError(HTTP_PRECONDITION_REQUIRED,
                    "The active browser context version is required");
            return;
        }

        final long expectedVersion;
        try {
            expectedVersion = Long.parseLong(rawVersion);
        } catch (NumberFormatException exception) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST, "Invalid browser context version");
            return;
        }
        if (expectedVersion < 1) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST, "Invalid browser context version");
            return;
        }

        Optional<byte[]> cookieHash = cookieCodec.hashFrom(request);
        if (cookieHash.isEmpty()) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }

        byte[] hash = cookieHash.orElseThrow();
        try {
            Instant now = Instant.now();
            Optional<BrowserSessionRecord> active = sessions.findActiveBrowserSession(hash, now);
            if (active.isEmpty()) {
                response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
                return;
            }

            BrowserSessionRecord resolved = active.orElseThrow();
            if (resolved.contextVersion() != expectedVersion) {
                response.sendError(HttpServletResponse.SC_CONFLICT, "The active browser context changed");
                return;
            }

            AccountSessionTokenRefreshService refresher = tokenRefreshServices.getIfAvailable();
            if (refresher != null) {
                AccountSessionTokenRefreshService.Result result;
                try {
                    result = refresher.refreshIfExpiring(resolved.activeAccountId(), now);
                } catch (RuntimeException exception) {
                    unavailable(response, 1);
                    return;
                }

                switch (result) {
                    case LEASE_NOT_ACQUIRED, STALE_LEASE -> {
                        unavailable(response, 1);
                        return;
                    }
                    case PROVIDER_REJECTED, PROVIDER_COOLDOWN -> {
                        unavailable(response, refresher.retryAfterSeconds(
                                resolved.activeAccountId(), Instant.now()));
                        return;
                    }
                    case SESSION_NOT_ACTIVE, REAUTHENTICATION_REQUIRED -> {
                        response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
                        return;
                    }
                    case REFRESHED, NOT_REQUIRED -> {
                        // Continue with a fresh database snapshot below.
                    }
                }
            }

            Optional<BrowserSessionRecord> current = sessions.findActiveBrowserSession(hash, Instant.now());
            if (current.isEmpty()) {
                response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
                return;
            }
            resolved = current.orElseThrow();
            if (resolved.contextVersion() != expectedVersion) {
                response.sendError(HttpServletResponse.SC_CONFLICT, "The active browser context changed");
                return;
            }

            Optional<String> accessToken;
            try {
                accessToken = sessions.resolveActiveAccessToken(hash, expectedVersion, Instant.now());
            } catch (RuntimeException exception) {
                unavailable(response, 1);
                return;
            }
            if (accessToken.isEmpty()) {
                response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
                return;
            }

            filterChain.doFilter(new InternalBearerRequest(request, accessToken.orElseThrow()), response);
        } finally {
            Arrays.fill(hash, (byte) 0);
        }
    }

    private static void unavailable(HttpServletResponse response, long retryAfterSeconds) {
        response.setHeader("Retry-After", Long.toString(Math.max(1, retryAfterSeconds)));
        response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
    }

    private static final class InternalBearerRequest extends HttpServletRequestWrapper {
        private final String authorization;

        private InternalBearerRequest(HttpServletRequest request, String accessToken) {
            super(request);
            this.authorization = "Bearer " + accessToken;
        }

        @Override
        public String getHeader(String name) {
            return "Authorization".equalsIgnoreCase(name) ? authorization : super.getHeader(name);
        }

        @Override
        public Enumeration<String> getHeaders(String name) {
            return "Authorization".equalsIgnoreCase(name)
                    ? Collections.enumeration(List.of(authorization))
                    : super.getHeaders(name);
        }

        @Override
        public Enumeration<String> getHeaderNames() {
            List<String> names = new ArrayList<>(Collections.list(super.getHeaderNames()));
            if (names.stream().noneMatch(name -> "Authorization".equalsIgnoreCase(name))) {
                names.add("Authorization");
            }
            return Collections.enumeration(names);
        }
    }
}
