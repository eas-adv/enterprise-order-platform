package com.easadv.enterpriseorderplatform.security;

import com.easadv.enterpriseorderplatform.sessions.application.BrowserSessionApplicationService;
import com.easadv.enterpriseorderplatform.sessions.application.contract.AccountSessionCredentials;
import com.easadv.enterpriseorderplatform.sessions.application.contract.CreatedBrowserSession;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;

/**
 * Converts a validated OIDC authorization-code callback into an opaque BFF browser session.
 *
 * <p>Only the two allowlisted registrations can create sessions. The ID token has already
 * passed Spring Security's OIDC signature, issuer, audience, expiry and nonce validation;
 * this handler additionally binds it to the expected registration and realm before token
 * material is transferred to encrypted server-side persistence.</p>
 */
@Component
@ConditionalOnProperty(prefix = "app.bff", name = "enabled", havingValue = "true")
@ConditionalOnProperty(prefix = "app.bff.oauth2-client", name = "enabled", havingValue = "true")
public final class BffOAuth2LoginSuccessHandler implements AuthenticationSuccessHandler {

    private static final Map<String, String> REGISTRATION_REALMS = Map.of(
            BffOAuth2ClientConfiguration.CUSTOMER_REGISTRATION_ID,
            "enterprise-order-platform-customers",
            BffOAuth2ClientConfiguration.STAFF_REGISTRATION_ID,
            "enterprise-order-platform"
    );

    private final BrowserSessionApplicationService browserSessions;
    private final OAuth2AuthorizedClientRepository authorizedClients;
    private final BffSessionCookieCodec sessionCookieCodec;
    private final String customerIssuer;
    private final String staffIssuer;
    private final String transactionCookieName;
    private final boolean transactionCookieSecure;
    private final URI successRedirect;
    private final URI signupSuccessRedirect;
    private final Duration sessionLifetime;

    public BffOAuth2LoginSuccessHandler(
            BrowserSessionApplicationService browserSessions,
            OAuth2AuthorizedClientRepository authorizedClients,
            BffSessionCookieCodec sessionCookieCodec,
            @Value("${app.security.customer.issuer-uri}") String customerIssuer,
            @Value("${app.security.staff.issuer-uri}") String staffIssuer,
            @Value("${app.bff.oauth2-client.transaction-cookie.name:__Host-eop_oidc_tx}") String transactionCookieName,
            @Value("${app.bff.oauth2-client.transaction-cookie.secure:true}") boolean transactionCookieSecure,
            @Value("${app.bff.login.success-redirect-uri:http://localhost:4200/}") String successRedirect,
            @Value("${app.bff.signup.success-redirect-uri:http://localhost:4200/auth/customer/verification-return}") String signupSuccessRedirect,
            @Value("${app.bff.session.lifetime-seconds:28800}") long sessionLifetimeSeconds
    ) {
        if (transactionCookieName == null || transactionCookieName.isBlank()
                || (transactionCookieName.startsWith("__Host-") && !transactionCookieSecure)
                || sessionLifetimeSeconds < 300 || sessionLifetimeSeconds > 86400) {
            throw new IllegalArgumentException("Invalid BFF OIDC login configuration");
        }
        this.browserSessions = browserSessions;
        this.authorizedClients = authorizedClients;
        this.sessionCookieCodec = sessionCookieCodec;
        this.customerIssuer = customerIssuer;
        this.staffIssuer = staffIssuer;
        this.transactionCookieName = transactionCookieName;
        this.transactionCookieSecure = transactionCookieSecure;
        this.successRedirect = validatedRedirect(successRedirect);
        this.signupSuccessRedirect = validatedRedirect(signupSuccessRedirect);
        this.sessionLifetime = Duration.ofSeconds(sessionLifetimeSeconds);
    }

    @Override
    public void onAuthenticationSuccess(
            HttpServletRequest request,
            HttpServletResponse response,
            Authentication authentication
    ) throws IOException, ServletException {
        if (!(authentication instanceof OAuth2AuthenticationToken oauth)
                || !(oauth.getPrincipal() instanceof OidcUser oidcUser)) {
            reject(response);
            return;
        }

        String registrationId = oauth.getAuthorizedClientRegistrationId();
        String expectedRealm = REGISTRATION_REALMS.get(registrationId);
        String expectedIssuer = expectedIssuer(registrationId);
        if (expectedRealm == null || expectedIssuer == null) {
            reject(response);
            return;
        }

        OAuth2AuthorizedClient authorizedClient =
                authorizedClients.loadAuthorizedClient(registrationId, authentication, request);
        if (authorizedClient == null
                || !registrationId.equals(authorizedClient.getClientRegistration().getRegistrationId())
                || !oauth.getName().equals(authorizedClient.getPrincipalName())
                || !matchesClientAudience(
                        oidcUser.getIdToken(),
                        authorizedClient.getClientRegistration().getClientId())) {
            reject(response);
            return;
        }

        OidcIdToken idToken = oidcUser.getIdToken();
        Instant now = Instant.now();
        OAuth2AccessToken accessToken = authorizedClient.getAccessToken();
        OAuth2RefreshToken refreshToken = authorizedClient.getRefreshToken();
        String subject = idToken.getSubject();
        String providerSessionId = idToken.getClaimAsString("sid");

        if (idToken.getIssuer() == null
                || !expectedIssuer.equals(idToken.getIssuer().toString())
                || !isUuid(subject)
                || !isUuid(providerSessionId)
                || !subject.equals(oidcUser.getSubject())
                || idToken.getExpiresAt() == null || !idToken.getExpiresAt().isAfter(now)
                || accessToken == null || accessToken.getTokenValue().isBlank()
                || accessToken.getExpiresAt() == null || !accessToken.getExpiresAt().isAfter(now)
                || refreshToken == null || refreshToken.getTokenValue().isBlank()
                || (refreshToken.getExpiresAt() != null && !refreshToken.getExpiresAt().isAfter(now))
                || !expectedRealm.equals(realmFromIssuer(expectedIssuer))) {
            reject(response);
            return;
        }

        byte[] accessTokenBytes = accessToken.getTokenValue().getBytes(StandardCharsets.UTF_8);
        byte[] refreshTokenBytes = refreshToken.getTokenValue().getBytes(StandardCharsets.UTF_8);
        try {
            AccountSessionCredentials credentials = new AccountSessionCredentials(
                    expectedIssuer,
                    subject,
                    authorizedClient.getClientRegistration().getClientId(),
                    expectedRealm,
                    accessTokenBytes,
                    refreshTokenBytes,
                    accessToken.getExpiresAt(),
                    refreshToken.getExpiresAt(),
                    providerSessionId
            );
            Duration lifetime = sessionLifetime;
            if (refreshToken.getExpiresAt() != null) {
                Duration remaining = Duration.between(now, refreshToken.getExpiresAt());
                if (remaining.compareTo(lifetime) < 0) {
                    lifetime = remaining;
                }
            }

            Object boundSessionHash = request.getAttribute(
                    BffOAuth2AuthorizationRequestRepository.CALLBACK_SESSION_COOKIE_HASH_ATTRIBUTE);
            if (boundSessionHash != null) {
                byte[] cookieHash = decodeBoundSessionHash(boundSessionHash);
                if (cookieHash == null) {
                    reject(response);
                    return;
                }
                try {
                    java.util.UUID enrolledAccountId = browserSessions.addAccount(cookieHash, credentials, now);
                    if (Boolean.TRUE.equals(request.getAttribute(
                            BffOAuth2AuthorizationRequestRepository.CALLBACK_SIGNUP_INTENT_ATTRIBUTE))) {
                        var currentSession = browserSessions.findBrowserSessionForEnrollment(cookieHash, now)
                                .orElse(null);
                        if (currentSession == null || !browserSessions.selectActiveAccount(
                                cookieHash, enrolledAccountId, currentSession.contextVersion(), now)) {
                            reject(response);
                            return;
                        }
                    }
                } catch (RuntimeException enrollmentFailure) {
                    reject(response);
                    return;
                } finally {
                    Arrays.fill(cookieHash, (byte) 0);
                }
            } else {
                CreatedBrowserSession created = browserSessions.create(credentials, now, lifetime);
                sessionCookieCodec.write(response, created.cookieValue(), lifetime);
            }
            clearTransactionCookie(response);
            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
            response.setHeader(HttpHeaders.PRAGMA, "no-cache");
            response.setStatus(HttpServletResponse.SC_SEE_OTHER);
            URI redirect = Boolean.TRUE.equals(request.getAttribute(
                    BffOAuth2AuthorizationRequestRepository.CALLBACK_SIGNUP_INTENT_ATTRIBUTE))
                    ? signupSuccessRedirect : successRedirect;
            response.setHeader(HttpHeaders.LOCATION, redirect.toASCIIString());
        } finally {
            Arrays.fill(accessTokenBytes, (byte) 0);
            Arrays.fill(refreshTokenBytes, (byte) 0);
        }
    }

    private static boolean isUuid(String value) {
        try {
            java.util.UUID.fromString(value);
            return true;
        } catch (RuntimeException exception) {
            return false;
        }
    }

    private static byte[] decodeBoundSessionHash(Object value) {
        if (!(value instanceof String encoded) || !encoded.matches("[A-Za-z0-9_-]{43}")) {
            return null;
        }
        try {
            byte[] decoded = Base64.getUrlDecoder().decode(encoded);
            if (decoded.length != 32
                    || !Base64.getUrlEncoder().withoutPadding().encodeToString(decoded).equals(encoded)) {
                Arrays.fill(decoded, (byte) 0);
                return null;
            }
            return decoded;
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private String expectedIssuer(String registrationId) {
        return switch (registrationId) {
            case BffOAuth2ClientConfiguration.CUSTOMER_REGISTRATION_ID -> customerIssuer;
            case BffOAuth2ClientConfiguration.STAFF_REGISTRATION_ID -> staffIssuer;
            default -> null;
        };
    }

    private static boolean matchesClientAudience(OidcIdToken idToken, String clientId) {
        if (idToken == null || clientId == null || clientId.isBlank()) {
            return false;
        }
        java.util.List<String> audience = idToken.getAudience();
        if (audience == null || !audience.contains(clientId)) {
            return false;
        }
        String authorizedParty = idToken.getClaimAsString("azp");
        return (authorizedParty == null || clientId.equals(authorizedParty))
                && (audience.size() == 1 || clientId.equals(authorizedParty));
    }

    private static String realmFromIssuer(String issuer) {
        try {
            URI uri = URI.create(issuer);
            if (!uri.isAbsolute() || uri.getHost() == null
                    || uri.getRawQuery() != null || uri.getRawFragment() != null
                    || uri.getPath() == null) {
                return null;
            }
            String[] segments = uri.getPath().split("/");
            return segments.length == 3 && segments[1].equals("realms")
                    ? segments[2] : null;
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private static URI validatedRedirect(String value) {
        URI uri = URI.create(value);
        if (!uri.isAbsolute() || uri.getHost() == null || uri.getUserInfo() != null
                || !("http".equalsIgnoreCase(uri.getScheme())
                    || "https".equalsIgnoreCase(uri.getScheme()))) {
            throw new IllegalArgumentException("BFF login success redirect must be an absolute HTTP(S) URI");
        }
        return uri;
    }

    private void reject(HttpServletResponse response) throws IOException {
        clearTransactionCookie(response);
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.setHeader(HttpHeaders.PRAGMA, "no-cache");
        response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
    }

    private void clearTransactionCookie(HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(transactionCookieName, "")
                .httpOnly(true)
                .secure(transactionCookieSecure)
                .sameSite("Lax")
                .path("/")
                .maxAge(Duration.ZERO)
                .build()
                .toString());
    }
}
