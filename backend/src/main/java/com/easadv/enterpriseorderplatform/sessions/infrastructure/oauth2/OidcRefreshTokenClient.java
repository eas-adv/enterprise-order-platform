package com.easadv.enterpriseorderplatform.sessions.infrastructure.oauth2;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Objects;

/**
 * Performs a confidential-client refresh-token grant against the registered OIDC provider.
 *
 * <p>The caller owns lease coordination and persistence. This component performs exactly
 * one provider request and never retries: a timeout or server-side failure can occur after
 * a rotating refresh token was consumed, so retrying the previous token is unsafe.</p>
 */
@Component
@ConditionalOnProperty(prefix = "app.bff", name = "enabled", havingValue = "true")
@ConditionalOnProperty(prefix = "app.bff.oauth2-client", name = "enabled", havingValue = "true")
public final class OidcRefreshTokenClient {

    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;

    public OidcRefreshTokenClient(ObjectMapper objectMapper) {
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    /**
     * Exchanges one refresh token. A successful response must contain a newly rotated
     * refresh token; absence is treated as ambiguous and must not cause reuse of the old one.
     */
    public RefreshedTokens refresh(ClientRegistration registration, String refreshToken) {
        if (registration == null || refreshToken == null || refreshToken.isBlank()) {
            throw new IllegalArgumentException("An OIDC registration and refresh token are required");
        }
        if (!ClientAuthenticationMethod.CLIENT_SECRET_BASIC.equals(
                registration.getClientAuthenticationMethod())) {
            throw new IllegalArgumentException("Only confidential clients using client_secret_basic are supported");
        }

        URI tokenUri = validatedTokenUri(registration.getProviderDetails().getTokenUri());
        String clientId = registration.getClientId();
        String clientSecret = registration.getClientSecret();
        if (blank(clientId) || blank(clientSecret)) {
            throw new IllegalArgumentException("OIDC confidential-client credentials are unavailable");
        }

        String form = "grant_type=refresh_token&refresh_token=" + encode(refreshToken);
        String basicCredentials = Base64.getEncoder().encodeToString(
                (clientId + ":" + clientSecret).getBytes(StandardCharsets.UTF_8));
        HttpRequest request = HttpRequest.newBuilder(tokenUri)
                .timeout(REQUEST_TIMEOUT)
                .header("Accept", "application/json")
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Authorization", "Basic " + basicCredentials)
                .POST(HttpRequest.BodyPublishers.ofString(form, StandardCharsets.UTF_8))
                .build();

        final HttpResponse<String> response;
        try {
            response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new TokenRefreshException(Outcome.AMBIGUOUS,
                    "OIDC refresh outcome is unknown", exception);
        } catch (IOException exception) {
            throw new TokenRefreshException(Outcome.AMBIGUOUS,
                    "OIDC refresh outcome is unknown", exception);
        }

        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            Outcome outcome = response.statusCode() == 400 && isInvalidGrant(response.body())
                    ? Outcome.INVALID_GRANT
                    : response.statusCode() >= 500 || response.statusCode() == 408
                        ? Outcome.AMBIGUOUS : Outcome.REJECTED;
            throw new TokenRefreshException(outcome, "OIDC provider rejected the refresh request");
        }

        try {
            JsonNode body = objectMapper.readTree(response.body());
            String accessToken = text(body, "access_token");
            String rotatedRefreshToken = text(body, "refresh_token");
            long expiresIn = positiveLong(body, "expires_in");
            if (blank(accessToken) || blank(rotatedRefreshToken)) {
                throw new IllegalArgumentException("Rotated token response is incomplete");
            }
            Instant receivedAt = Instant.now();
            Long refreshExpiresIn = optionalPositiveLong(body, "refresh_expires_in");
            return new RefreshedTokens(
                    accessToken,
                    rotatedRefreshToken,
                    receivedAt.plusSeconds(expiresIn),
                    refreshExpiresIn == null ? null : receivedAt.plusSeconds(refreshExpiresIn)
            );
        } catch (Exception exception) {
            if (exception instanceof TokenRefreshException refreshException) {
                throw refreshException;
            }
            throw new TokenRefreshException(Outcome.AMBIGUOUS,
                    "OIDC provider returned an unusable refresh response", exception);
        }
    }

    private static URI validatedTokenUri(String value) {
        try {
            URI uri = URI.create(value);
            if (!uri.isAbsolute() || uri.getHost() == null || uri.getUserInfo() != null
                    || uri.getRawQuery() != null || uri.getRawFragment() != null
                    || !("http".equalsIgnoreCase(uri.getScheme())
                        || "https".equalsIgnoreCase(uri.getScheme()))) {
                throw new IllegalArgumentException("OIDC token endpoint URI is invalid");
            }
            return uri;
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("OIDC token endpoint URI is invalid", exception);
        }
    }

    private boolean isInvalidGrant(String responseBody) {
        try {
            return "invalid_grant".equals(objectMapper.readTree(responseBody).path("error").asText());
        } catch (Exception ignored) {
            return false;
        }
    }

    private static String text(JsonNode body, String field) {
        JsonNode value = body == null ? null : body.get(field);
        return value != null && value.isTextual() ? value.asText() : null;
    }

    private static long positiveLong(JsonNode body, String field) {
        Long value = optionalPositiveLong(body, field);
        if (value == null) {
            throw new IllegalArgumentException("OIDC token response has invalid " + field);
        }
        return value;
    }

    private static Long optionalPositiveLong(JsonNode body, String field) {
        JsonNode value = body == null ? null : body.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.canConvertToLong() || value.longValue() <= 0) {
            throw new IllegalArgumentException("OIDC token response has invalid " + field);
        }
        return value.longValue();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    public record RefreshedTokens(
            String accessToken,
            String refreshToken,
            Instant accessTokenExpiresAt,
            Instant refreshTokenExpiresAt
    ) {
        public RefreshedTokens {
            if (blank(accessToken) || blank(refreshToken)
                    || accessTokenExpiresAt == null) {
                throw new IllegalArgumentException("Refreshed OIDC tokens are invalid");
            }
        }

        @Override
        public String toString() {
            return "RefreshedTokens[accessToken=<redacted>, refreshToken=<redacted>, expiries="
                    + accessTokenExpiresAt + "/" + refreshTokenExpiresAt + "]";
        }
    }

    public enum Outcome {
        INVALID_GRANT,
        REJECTED,
        AMBIGUOUS
    }

    public static final class TokenRefreshException extends RuntimeException {
        private final Outcome outcome;

        public TokenRefreshException(Outcome outcome, String message) {
            super(message);
            this.outcome = Objects.requireNonNull(outcome);
        }

        public TokenRefreshException(Outcome outcome, String message, Throwable cause) {
            super(message, cause);
            this.outcome = Objects.requireNonNull(outcome);
        }

        public Outcome outcome() {
            return outcome;
        }
    }
}
