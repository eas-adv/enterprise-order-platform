package com.easadv.enterpriseorderplatform.sessions.infrastructure.oauth2;

import com.easadv.enterpriseorderplatform.sessions.application.contract.AccountSessionRevocationTask;
import com.easadv.enterpriseorderplatform.sessions.application.contract.ProviderSessionRevoker;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Revokes one exact online Keycloak user session by its OIDC sid.
 * This adapter is disabled unless the BFF OAuth2 client and provider-revocation gates are enabled.
 */
@Component
@ConditionalOnProperty(prefix = "app.bff", name = "enabled", havingValue = "true")
@ConditionalOnProperty(prefix = "app.bff.oauth2-client", name = "enabled", havingValue = "true")
@ConditionalOnProperty(prefix = "app.bff.provider-revocation", name = "enabled", havingValue = "true")
public final class KeycloakAdminSessionRevoker implements ProviderSessionRevoker {

    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(8);
    private static final String CUSTOMER_REGISTRATION = "customer-bff";
    private static final String STAFF_REGISTRATION = "staff-bff";
    private static final String UUID_PATTERN = "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";

    private final ObjectMapper objectMapper;
    private final ClientRegistrationRepository registrations;
    private final HttpClient httpClient;
    private final Map<String, AdminCredentials> adminCredentials;

    public KeycloakAdminSessionRevoker(
            ObjectMapper objectMapper,
            ClientRegistrationRepository registrations,
            @Value("${KEYCLOAK_BFF_CUSTOMER_ADMIN_CLIENT_ID}") String customerAdminClientId,
            @Value("${KEYCLOAK_BFF_CUSTOMER_ADMIN_CLIENT_SECRET}") String customerAdminClientSecret,
            @Value("${KEYCLOAK_BFF_STAFF_ADMIN_CLIENT_ID}") String staffAdminClientId,
            @Value("${KEYCLOAK_BFF_STAFF_ADMIN_CLIENT_SECRET}") String staffAdminClientSecret
    ) {
        this.objectMapper = Objects.requireNonNull(objectMapper);
        this.registrations = Objects.requireNonNull(registrations);
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        this.adminCredentials = Map.of(
                CUSTOMER_REGISTRATION, new AdminCredentials(customerAdminClientId, customerAdminClientSecret),
                STAFF_REGISTRATION, new AdminCredentials(staffAdminClientId, staffAdminClientSecret));
    }

    @Override
    public void revoke(AccountSessionRevocationTask task) {
        if (task == null || blank(task.providerSessionId())) {
            throw new ProviderSessionRevocationException("The account has no validated provider session id");
        }
        requireUuid(task.subject(), "subject");
        requireUuid(task.providerSessionId(), "provider session id");

        String registrationId = registrationId(task.realm());
        ClientRegistration registration = registrations.findByRegistrationId(registrationId);
        if (registration == null
                || !task.issuer().equals(registration.getProviderDetails().getIssuerUri())
                || !task.clientId().equals(registration.getClientId())) {
            throw new ProviderSessionRevocationException("The account does not match an allowlisted BFF OIDC registration");
        }

        URI adminRealmUri = adminRealmUri(registration.getProviderDetails().getIssuerUri(), task.realm());
        AdminCredentials credentials = adminCredentials.get(registrationId);
        String accessToken = adminAccessToken(registration, credentials);
        JsonNode sessions = userSessions(adminRealmUri, task.subject(), accessToken);
        JsonNode exact = findSession(sessions, task.providerSessionId(), task.subject());
        if (exact == null || !hasClient(exact, task.clientId())) {
            return;
        }

        URI deleteUri = adminRealmUri.resolve("sessions/" + encodePath(task.providerSessionId()));
        HttpResponse<String> deletion = send(HttpRequest.newBuilder(deleteUri)
                .timeout(REQUEST_TIMEOUT)
                .header("Accept", "application/json")
                .header("Authorization", "Bearer " + accessToken)
                .DELETE()
                .build());
        if (deletion.statusCode() != 204 && deletion.statusCode() != 404) {
            throw new ProviderSessionRevocationException("Keycloak rejected targeted user-session revocation");
        }

        JsonNode remaining = userSessions(adminRealmUri, task.subject(), accessToken);
        JsonNode stillPresent = findSession(remaining, task.providerSessionId(), task.subject());
        if (stillPresent != null && hasClient(stillPresent, task.clientId())) {
            throw new ProviderSessionRevocationException("Keycloak still reports the targeted BFF user session");
        }
    }

    private String adminAccessToken(ClientRegistration registration, AdminCredentials credentials) {
        if (blank(credentials.clientId()) || blank(credentials.clientSecret())) {
            throw new ProviderSessionRevocationException("Keycloak admin service-account credentials are unavailable");
        }
        URI tokenUri = URI.create(registration.getProviderDetails().getIssuerUri()
                + "/protocol/openid-connect/token");
        String basic = Base64.getEncoder().encodeToString(
                (credentials.clientId() + ":" + credentials.clientSecret()).getBytes(StandardCharsets.UTF_8));
        HttpRequest request = HttpRequest.newBuilder(tokenUri)
                .timeout(REQUEST_TIMEOUT)
                .header("Accept", "application/json")
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Authorization", "Basic " + basic)
                .POST(HttpRequest.BodyPublishers.ofString("grant_type=client_credentials"))
                .build();
        HttpResponse<String> response = send(request);
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new ProviderSessionRevocationException("Keycloak admin token request failed");
        }
        try {
            String token = objectMapper.readTree(response.body()).path("access_token").asText();
            if (blank(token)) {
                throw new ProviderSessionRevocationException("Keycloak admin token response was incomplete");
            }
            return token;
        } catch (IOException exception) {
            throw new ProviderSessionRevocationException("Keycloak admin token response was unusable", exception);
        }
    }

    private JsonNode userSessions(URI adminRealmUri, String subject, String accessToken) {
        URI uri = adminRealmUri.resolve("users/" + encodePath(subject) + "/sessions");
        HttpResponse<String> response = send(HttpRequest.newBuilder(uri)
                .timeout(REQUEST_TIMEOUT)
                .header("Accept", "application/json")
                .header("Authorization", "Bearer " + accessToken)
                .GET()
                .build());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new ProviderSessionRevocationException("Keycloak user-session lookup failed");
        }
        try {
            JsonNode body = objectMapper.readTree(response.body());
            if (!body.isArray()) {
                throw new ProviderSessionRevocationException("Keycloak user-session response was not a list");
            }
            return body;
        } catch (IOException exception) {
            throw new ProviderSessionRevocationException("Keycloak user-session response was unusable", exception);
        }
    }

    private static JsonNode findSession(JsonNode sessions, String sessionId, String subject) {
        for (JsonNode session : sessions) {
            if (sessionId.equals(session.path("id").asText())) {
                if (!subject.equals(session.path("userId").asText())) {
                    throw new ProviderSessionRevocationException("Keycloak session owner did not match the account");
                }
                return session;
            }
        }
        return null;
    }

    private static boolean hasClient(JsonNode session, String clientId) {
        JsonNode clients = session.path("clients");
        if (!clients.isObject()) {
            return false;
        }
        Iterator<JsonNode> values = clients.elements();
        while (values.hasNext()) {
            if (clientId.equals(values.next().asText())) {
                return true;
            }
        }
        return false;
    }

    private static URI adminRealmUri(String issuer, String expectedRealm) {
        URI issuerUri = URI.create(issuer);
        String path = issuerUri.getRawPath();
        int realmMarker = path.lastIndexOf("/realms/");
        if (realmMarker < 0 || !path.substring(realmMarker + 8).equals(expectedRealm)
                || issuerUri.getHost() == null || issuerUri.getUserInfo() != null
                || !("http".equalsIgnoreCase(issuerUri.getScheme())
                    || "https".equalsIgnoreCase(issuerUri.getScheme()))) {
            throw new ProviderSessionRevocationException("OIDC issuer and Keycloak realm did not match");
        }
        String prefix = path.substring(0, realmMarker);
        return URI.create(issuerUri.getScheme() + "://" + issuerUri.getRawAuthority()
                + prefix + "/admin/realms/" + encodePath(expectedRealm) + "/");
    }

    private static String registrationId(String realm) {
        if ("enterprise-order-platform-customers".equals(realm)) {
            return CUSTOMER_REGISTRATION;
        }
        if ("enterprise-order-platform".equals(realm)) {
            return STAFF_REGISTRATION;
        }
        throw new ProviderSessionRevocationException("The Keycloak realm is not allowlisted");
    }

    private HttpResponse<String> send(HttpRequest request) {
        try {
            return httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ProviderSessionRevocationException("Keycloak session revocation outcome is unknown", exception);
        } catch (IOException exception) {
            throw new ProviderSessionRevocationException("Keycloak session revocation outcome is unknown", exception);
        }
    }

    private static void requireUuid(String value, String field) {
        if (value == null || !value.matches(UUID_PATTERN)) {
            throw new ProviderSessionRevocationException("The Keycloak " + field + " is invalid");
        }
        UUID.fromString(value);
    }

    private static String encodePath(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private record AdminCredentials(String clientId, String clientSecret) { }

    public static final class ProviderSessionRevocationException extends RuntimeException {
        public ProviderSessionRevocationException(String message) {
            super(message);
        }

        public ProviderSessionRevocationException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
