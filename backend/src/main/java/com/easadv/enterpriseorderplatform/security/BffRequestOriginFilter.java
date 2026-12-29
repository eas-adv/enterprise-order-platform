package com.easadv.enterpriseorderplatform.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;

/**
 * Requires an exact trusted browser origin for every state-changing BFF request.
 * This is an additional CSRF boundary; it does not replace the CSRF token.
 */
final class BffRequestOriginFilter extends OncePerRequestFilter {

    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

    private final URI trustedOrigin;
    private final boolean enforceAuthorizationNavigationOrigin;

    BffRequestOriginFilter(String allowedOrigin) {
        this(allowedOrigin, false);
    }

    BffRequestOriginFilter(String allowedOrigin, boolean enforceAuthorizationNavigationOrigin) {
        this.trustedOrigin = parseOrigin(allowedOrigin, false);
        this.enforceAuthorizationNavigationOrigin = enforceAuthorizationNavigationOrigin;
        if (trustedOrigin == null) {
            throw new IllegalArgumentException("A valid absolute BFF browser origin is required");
        }
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        boolean safeMethod = SAFE_METHODS.contains(request.getMethod().toUpperCase(Locale.ROOT));
        boolean authorizationNavigation = enforceAuthorizationNavigationOrigin
                && request.getServletPath().startsWith("/oauth2/authorization/");
        if (safeMethod && !authorizationNavigation) {
            filterChain.doFilter(request, response);
            return;
        }

        String origin = request.getHeader("Origin");
        if (origin == null || origin.isBlank()) {
            String referer = request.getHeader("Referer");
            origin = referer == null || referer.isBlank() ? null : referer;
        }

        if (!matchesTrustedOrigin(origin)) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private boolean matchesTrustedOrigin(String value) {
        if (value == null || value.indexOf(',') >= 0) {
            return false;
        }
        URI candidate = parseOrigin(value, true);
        return candidate != null
                && trustedOrigin.getScheme().equalsIgnoreCase(candidate.getScheme())
                && trustedOrigin.getHost().equalsIgnoreCase(candidate.getHost())
                && effectivePort(trustedOrigin) == effectivePort(candidate);
    }

    private static URI parseOrigin(String value, boolean allowRefererPath) {
        try {
            URI uri = new URI(value);
            if (!uri.isAbsolute() || uri.getHost() == null
                    || uri.getUserInfo() != null || uri.getQuery() != null
                    || uri.getFragment() != null
                    || !(uri.getScheme().equalsIgnoreCase("http")
                         || uri.getScheme().equalsIgnoreCase("https"))
                    || (!allowRefererPath && uri.getRawPath() != null
                        && !uri.getRawPath().isEmpty() && !"/".equals(uri.getRawPath()))) {
                return null;
            }
            return uri;
        } catch (URISyntaxException exception) {
            return null;
        }
    }

    private static int effectivePort(URI uri) {
        if (uri.getPort() >= 0) {
            return uri.getPort();
        }
        return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }
}
