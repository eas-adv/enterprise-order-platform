package com.easadv.enterpriseorderplatform.sessions.infrastructure.oauth2;

import com.easadv.enterpriseorderplatform.sessions.application.contract.AccountSessionRevocationTask;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class KeycloakAdminSessionRevokerTest {

    private static final String REALM = "enterprise-order-platform";
    private static final String CLIENT_ID = "enterprise-order-platform-staff-bff";
    private final UUID subject = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();
    private HttpServer server;
    private AtomicBoolean revoked;
    private AtomicBoolean otherClientOnly;

    @BeforeEach
    void startKeycloakAdminStub() throws Exception {
        revoked = new AtomicBoolean();
        otherClientOnly = new AtomicBoolean();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/realms/" + REALM + "/protocol/openid-connect/token", exchange -> {
            byte[] body = "{\"access_token\":\"admin-token\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.createContext("/admin/realms/" + REALM + "/users/" + subject + "/sessions", exchange -> {
            byte[] body;
            if (revoked.get()) {
                body = "[]".getBytes(StandardCharsets.UTF_8);
            } else if (otherClientOnly.get()) {
                body = ("[{\"id\":\"" + sessionId + "\",\"userId\":\"" + subject
                        + "\",\"clients\":{\"internal-client-uuid\":\"unrelated-client\"}}]")
                        .getBytes(StandardCharsets.UTF_8);
            } else {
                body = ("[{\"id\":\"" + sessionId + "\",\"userId\":\"" + subject
                        + "\",\"clients\":{\"internal-client-uuid\":\"" + CLIENT_ID + "\"}}]")
                        .getBytes(StandardCharsets.UTF_8);
            }
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.createContext("/admin/realms/" + REALM + "/sessions/" + sessionId, exchange -> {
            if ("DELETE".equals(exchange.getRequestMethod())) {
                revoked.set(true);
                exchange.sendResponseHeaders(204, -1);
            } else {
                exchange.sendResponseHeaders(405, -1);
            }
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void revokesOnlyTheExactValidatedUserSessionAndVerifiesItsAbsence() {
        revoker().revoke(task());
        assertThat(revoked).isTrue();
    }

    @Test
    void doesNotDeleteAnExactSessionThatDoesNotContainTheBffClient() {
        otherClientOnly.set(true);
        revoker().revoke(task());
        assertThat(revoked).isFalse();
    }

    @Test
    void rejectsNonUuidProviderIdentityBeforeCallingTheAdminApi() {
        AccountSessionRevocationTask invalid = new AccountSessionRevocationTask(
                UUID.randomUUID(), UUID.randomUUID(), issuer(), "not-a-user-uuid",
                CLIENT_ID, REALM, sessionId.toString(), UUID.randomUUID(), 1);
        assertThatThrownBy(() -> revoker().revoke(invalid))
                .isInstanceOf(KeycloakAdminSessionRevoker.ProviderSessionRevocationException.class);
        assertThat(revoked).isFalse();
    }

    private KeycloakAdminSessionRevoker revoker() {
        ClientRegistration registration = ClientRegistration.withRegistrationId("staff-bff")
                .clientId(CLIENT_ID)
                .clientSecret("bff-client-secret")
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri(issuer() + "/login/oauth2/code/staff-bff")
                .scope("openid", "profile", "email")
                .authorizationUri(issuer() + "/protocol/openid-connect/auth")
                .tokenUri(issuer() + "/protocol/openid-connect/token")
                .userInfoUri(issuer() + "/protocol/openid-connect/userinfo")
                .userNameAttributeName("sub")
                .clientName("Staff BFF")
                .issuerUri(issuer())
                .build();
        return new KeycloakAdminSessionRevoker(
                new ObjectMapper(),
                new InMemoryClientRegistrationRepository(registration),
                "customer-admin", "customer-admin-secret",
                "staff-admin", "staff-admin-secret");
    }

    private AccountSessionRevocationTask task() {
        return new AccountSessionRevocationTask(
                UUID.randomUUID(), UUID.randomUUID(), issuer(), subject.toString(),
                CLIENT_ID, REALM, sessionId.toString(), UUID.randomUUID(), 1);
    }

    private String issuer() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/realms/" + REALM;
    }
}
