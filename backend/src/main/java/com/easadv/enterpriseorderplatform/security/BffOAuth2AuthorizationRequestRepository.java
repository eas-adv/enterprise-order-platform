package com.easadv.enterpriseorderplatform.security;

import com.easadv.enterpriseorderplatform.sessions.application.contract.TokenCipher;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseCookie;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Persists short-lived OIDC authorization requests without an HTTP session.
 *
 * <p>The state and browser transaction cookie are independently hashed for lookup.
 * The complete authorization request, including the PKCE verifier and OIDC nonce,
 * is encrypted before it reaches PostgreSQL. A callback must present both the
 * original state and the same HttpOnly browser transaction cookie. Consumption is
 * an atomic DELETE, so a callback cannot replay the authorization request.</p>
 */
@Component
@ConditionalOnProperty(prefix = "app.bff", name = "enabled", havingValue = "true")
@ConditionalOnProperty(prefix = "app.bff.oauth2-client", name = "enabled", havingValue = "true")
public class BffOAuth2AuthorizationRequestRepository
        implements AuthorizationRequestRepository<OAuth2AuthorizationRequest> {

    private static final int HASH_LENGTH = 32;
    private static final int TRANSACTION_SECRET_LENGTH = 32;
    private static final int MAX_STATE_LENGTH = 512;
    private static final String ASSOCIATED_DATA_PREFIX = "eop-bff-oidc-authorization-v1:";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final JdbcTemplate jdbc;
    private final TokenCipher tokenCipher;
    private final ObjectMapper objectMapper;
    private final String transactionCookieName;
    private final boolean secureCookie;
    private final Duration requestLifetime;

    public BffOAuth2AuthorizationRequestRepository(
            JdbcTemplate jdbc,
            TokenCipher tokenCipher,
            ObjectMapper objectMapper,
            @Value("${app.bff.oauth2-client.transaction-cookie.name:__Host-eop_oidc_tx}") String transactionCookieName,
            @Value("${app.bff.oauth2-client.transaction-cookie.secure:true}") boolean secureCookie,
            @Value("${app.bff.oauth2-client.authorization-request-lifetime-seconds:300}") long lifetimeSeconds
    ) {
        if (transactionCookieName == null || transactionCookieName.isBlank()
                || lifetimeSeconds < 30 || lifetimeSeconds > 600
                || (transactionCookieName.startsWith("__Host-") && !secureCookie)) {
            throw new IllegalArgumentException("Invalid BFF OIDC transaction cookie configuration");
        }
        this.jdbc = jdbc;
        this.tokenCipher = tokenCipher;
        this.objectMapper = objectMapper;
        this.transactionCookieName = transactionCookieName;
        this.secureCookie = secureCookie;
        this.requestLifetime = Duration.ofSeconds(lifetimeSeconds);
    }

    @Override
    public OAuth2AuthorizationRequest loadAuthorizationRequest(HttpServletRequest request) {
        String state = request.getParameter("state");
        Optional<String> transactionCookie = transactionCookie(request);
        if (!validState(state) || transactionCookie.isEmpty()) {
            return null;
        }

        byte[] stateHash = sha256(state.getBytes(StandardCharsets.UTF_8));
        byte[] transactionHash = sha256(transactionCookie.orElseThrow()
                .getBytes(StandardCharsets.US_ASCII));

        List<byte[]> encrypted = jdbc.query("""
                SELECT request_ciphertext
                FROM sessions.oidc_authorization_request
                WHERE state_hash = ? AND browser_transaction_hash = ?
                  AND expires_at > ?
                """,
                (rs, row) -> rs.getBytes("request_ciphertext"),
                stateHash, transactionHash, Timestamp.from(Instant.now()));

        if (encrypted.isEmpty()) {
            return null;
        }
        return deserialize(tokenCipher.decrypt(
                encrypted.getFirst(), associatedData(stateHash, transactionHash)));
    }

    @Override
    public void saveAuthorizationRequest(
            OAuth2AuthorizationRequest authorizationRequest,
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        if (authorizationRequest == null) {
            removeAuthorizationRequest(request, response);
            return;
        }

        String state = authorizationRequest.getState();
        if (!validState(state)) {
            throw new IllegalArgumentException("OIDC authorization request must contain a valid state");
        }

        String transactionValue = transactionCookie(request).orElseGet(() -> {
            byte[] secret = new byte[TRANSACTION_SECRET_LENGTH];
            RANDOM.nextBytes(secret);
            String value = Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
            response.addHeader("Set-Cookie", ResponseCookie.from(transactionCookieName, value)
                    .httpOnly(true)
                    .secure(secureCookie)
                    .sameSite("Lax")
                    .path("/")
                    .maxAge(requestLifetime)
                    .build()
                    .toString());
            return value;
        });

        byte[] stateHash = sha256(state.getBytes(StandardCharsets.UTF_8));
        byte[] transactionHash = sha256(transactionValue.getBytes(StandardCharsets.US_ASCII));
        byte[] encrypted = tokenCipher.encrypt(
                serialize(authorizationRequest), associatedData(stateHash, transactionHash));

        Instant now = Instant.now();
        jdbc.update("""
                DELETE FROM sessions.oidc_authorization_request
                WHERE expires_at <= ?
                """, Timestamp.from(now));
        jdbc.update("""
                INSERT INTO sessions.oidc_authorization_request
                    (state_hash, browser_transaction_hash, request_ciphertext,
                     created_at, expires_at)
                VALUES (?, ?, ?, ?, ?)
                """,
                stateHash, transactionHash, encrypted,
                Timestamp.from(now), Timestamp.from(now.plus(requestLifetime)));
    }

    @Override
    public OAuth2AuthorizationRequest removeAuthorizationRequest(
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        String state = request.getParameter("state");
        Optional<String> transactionCookie = transactionCookie(request);
        if (!validState(state) || transactionCookie.isEmpty()) {
            return null;
        }

        byte[] stateHash = sha256(state.getBytes(StandardCharsets.UTF_8));
        byte[] transactionHash = sha256(transactionCookie.orElseThrow()
                .getBytes(StandardCharsets.US_ASCII));

        List<byte[]> encrypted = jdbc.query("""
                DELETE FROM sessions.oidc_authorization_request
                WHERE state_hash = ? AND browser_transaction_hash = ?
                  AND expires_at > ?
                RETURNING request_ciphertext
                """,
                (rs, row) -> rs.getBytes("request_ciphertext"),
                stateHash, transactionHash, Timestamp.from(Instant.now()));

        if (encrypted.isEmpty()) {
            return null;
        }
        return deserialize(tokenCipher.decrypt(
                encrypted.getFirst(), associatedData(stateHash, transactionHash)));
    }

    private Optional<String> transactionCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return Optional.empty();
        }

        String value = null;
        int matches = 0;
        for (Cookie cookie : cookies) {
            if (transactionCookieName.equals(cookie.getName())) {
                value = cookie.getValue();
                matches++;
            }
        }
        if (matches != 1 || value == null) {
            return Optional.empty();
        }

        try {
            byte[] decoded = Base64.getUrlDecoder().decode(value);
            return decoded.length == TRANSACTION_SECRET_LENGTH
                    ? Optional.of(value) : Optional.empty();
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }

    private byte[] serialize(OAuth2AuthorizationRequest request) {
        AuthorizationRequestPayload payload = new AuthorizationRequestPayload(
                request.getAuthorizationUri(),
                request.getClientId(),
                request.getRedirectUri(),
                request.getScopes(),
                request.getState(),
                request.getAuthorizationRequestUri(),
                request.getAdditionalParameters(),
                request.getAttributes());
        try {
            return objectMapper.writeValueAsBytes(payload);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize OIDC authorization request", exception);
        }
    }

    private OAuth2AuthorizationRequest deserialize(byte[] encryptedPayload) {
        try {
            AuthorizationRequestPayload payload =
                    objectMapper.readValue(encryptedPayload, AuthorizationRequestPayload.class);
            return OAuth2AuthorizationRequest.authorizationCode()
                    .authorizationUri(payload.authorizationUri())
                    .clientId(payload.clientId())
                    .redirectUri(payload.redirectUri())
                    .scopes(payload.scopes())
                    .state(payload.state())
                    .authorizationRequestUri(payload.authorizationRequestUri())
                    .additionalParameters(parameters -> parameters.putAll(payload.additionalParameters()))
                    .attributes(attributes -> attributes.putAll(payload.attributes()))
                    .build();
        } catch (IOException | RuntimeException exception) {
            throw new IllegalStateException("Unable to restore OIDC authorization request", exception);
        }
    }

    private static byte[] associatedData(byte[] stateHash, byte[] transactionHash) {
        byte[] prefix = ASSOCIATED_DATA_PREFIX.getBytes(StandardCharsets.US_ASCII);
        return ByteBuffer.allocate(prefix.length + stateHash.length + transactionHash.length)
                .put(prefix)
                .put(stateHash)
                .put(transactionHash)
                .array();
    }

    private static byte[] sha256(byte[] value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private static boolean validState(String state) {
        return state != null && !state.isBlank() && state.length() <= MAX_STATE_LENGTH;
    }

    private record AuthorizationRequestPayload(
            String authorizationUri,
            String clientId,
            String redirectUri,
            java.util.Set<String> scopes,
            String state,
            String authorizationRequestUri,
            Map<String, Object> additionalParameters,
            Map<String, Object> attributes
    ) {
    }
}
