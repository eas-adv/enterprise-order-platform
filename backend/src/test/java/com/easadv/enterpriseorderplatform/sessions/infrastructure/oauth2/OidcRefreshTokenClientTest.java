package com.easadv.enterpriseorderplatform.sessions.infrastructure.oauth2;

import com.easadv.enterpriseorderplatform.sessions.infrastructure.oauth2.OidcRefreshTokenClient.Outcome;
import com.easadv.enterpriseorderplatform.sessions.infrastructure.oauth2.OidcRefreshTokenClient.TokenRefreshException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OidcRefreshTokenClientTest {

    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void exchangesRefreshTokenAndRequiresRotatedRefreshToken() throws Exception {
        AtomicReference<String> authorization = new AtomicReference<>();
        AtomicReference<String> form = new AtomicReference<>();
        startServer(200, """
                {"access_token":"new-access","refresh_token":"new-refresh",
                 "token_type":"Bearer","expires_in":300,"refresh_expires_in":1800}
                """, authorization, form);

        var tokens = client().refresh(registration(), "old refresh/token");

        assertThat(tokens.accessToken()).isEqualTo("new-access");
        assertThat(tokens.refreshToken()).isEqualTo("new-refresh");
        assertThat(tokens.accessTokenExpiresAt()).isAfter(Instant.now());
        assertThat(tokens.refreshTokenExpiresAt()).isAfter(tokens.accessTokenExpiresAt());
        assertThat(authorization.get()).isEqualTo("Basic " + Base64.getEncoder().encodeToString(
                "test-client:test-secret".getBytes(StandardCharsets.UTF_8)));
        assertThat(form.get()).contains("grant_type=refresh_token")
                .contains("refresh_token=old+refresh%2Ftoken");
    }

    @Test
    void classifiesInvalidGrantAsDefinitiveReauthenticationRequirement() throws Exception {
        startServer(400, "{\"error\":\"invalid_grant\"}", null, null);

        assertThatThrownBy(() -> client().refresh(registration(), "expired-refresh"))
                .isInstanceOf(TokenRefreshException.class)
                .extracting("outcome")
                .isEqualTo(Outcome.INVALID_GRANT);
    }

    @Test
    void classifiesProviderServerFailureAsAmbiguousWithoutRetrying() throws Exception {
        startServer(503, "{\"error\":\"temporarily_unavailable\"}", null, null);

        assertThatThrownBy(() -> client().refresh(registration(), "possibly-rotated"))
                .isInstanceOf(TokenRefreshException.class)
                .extracting("outcome")
                .isEqualTo(Outcome.AMBIGUOUS);
    }

    @Test
    void classifiesSuccessfulButIncompleteRotatingResponseAsAmbiguous() throws Exception {
        startServer(200, """
                {"access_token":"new-access","token_type":"Bearer","expires_in":300}
                """, null, null);

        assertThatThrownBy(() -> client().refresh(registration(), "possibly-rotated"))
                .isInstanceOf(TokenRefreshException.class)
                .extracting("outcome")
                .isEqualTo(Outcome.AMBIGUOUS);
    }

    private OidcRefreshTokenClient client() {
        return new OidcRefreshTokenClient(new ObjectMapper());
    }

    private ClientRegistration registration() {
        return ClientRegistration.withRegistrationId("customer-bff")
                .clientId("test-client")
                .clientSecret("test-secret")
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("http://localhost/callback")
                .scope("openid", "profile", "email")
                .authorizationUri("http://localhost/authorize")
                .tokenUri("http://127.0.0.1:" + server.getAddress().getPort() + "/token")
                .userInfoUri("http://localhost/userinfo")
                .userNameAttributeName("sub")
                .clientName("Test")
                .build();
    }

    private void startServer(
            int status,
            String responseBody,
            AtomicReference<String> authorization,
            AtomicReference<String> form
    ) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/token", exchange -> {
            if (authorization != null) {
                authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            }
            if (form != null) {
                form.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            }
            byte[] body = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            try (var output = exchange.getResponseBody()) {
                output.write(body);
            }
        });
        server.start();
    }
}
