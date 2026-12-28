package com.easadv.enterpriseorderplatform.security;

import com.easadv.enterpriseorderplatform.sessions.infrastructure.crypto.AesGcmTokenCipher;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.times;
import org.mockito.ArgumentCaptor;

class BffOAuth2AuthorizationRequestRepositoryTest {

    private static final byte[] TEST_KEY =
            "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.US_ASCII);

    @Test
    void authorizationRequestIsEncryptedAndBoundToAnHttpOnlyTransactionCookie() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1);
        var cipher = new AesGcmTokenCipher(TEST_KEY, new SecureRandom());
        var repository = new BffOAuth2AuthorizationRequestRepository(
                jdbc, cipher, new ObjectMapper(), "EOP_OIDC_TX", false, 300);
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();

        OAuth2AuthorizationRequest authorizationRequest =
                OAuth2AuthorizationRequest.authorizationCode()
                        .authorizationUri("https://issuer.example/authorize")
                        .clientId("eop-bff-client")
                        .redirectUri("http://localhost:8080/login/oauth2/code/customer-bff")
                        .scopes(Set.of("openid", "profile"))
                        .state("high-entropy-state-value")
                        .additionalParameters(Map.of("code_challenge", "challenge-value"))
                        .attributes(Map.of(
                                "code_verifier", "pkce-verifier-must-be-encrypted",
                                "nonce", "oidc-nonce-must-be-encrypted",
                                "registration_id", "customer-bff"))
                        .build();

        repository.saveAuthorizationRequest(authorizationRequest, request, response);

        String setCookie = response.getHeader("Set-Cookie");
        assertThat(setCookie)
                .startsWith("EOP_OIDC_TX=")
                .contains("HttpOnly")
                .contains("SameSite=Lax")
                .contains("Path=/")
                .doesNotContain("Domain=");

        ArgumentCaptor<Object[]> arguments = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc, times(2)).update(anyString(), arguments.capture());
        byte[] persistedCiphertext = (byte[]) arguments.getAllValues().get(1)[2];
        assertThat(persistedCiphertext)
                .isNotEmpty()
                .isNotEqualTo("pkce-verifier-must-be-encrypted".getBytes(StandardCharsets.UTF_8))
                .isNotEqualTo("oidc-nonce-must-be-encrypted".getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void callbackWithoutTheBrowserTransactionCookieFailsClosedBeforeDatabaseLookup() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        var repository = new BffOAuth2AuthorizationRequestRepository(
                jdbc,
                new AesGcmTokenCipher(TEST_KEY, new SecureRandom()),
                new ObjectMapper(),
                "EOP_OIDC_TX",
                false,
                300);
        var callback = new MockHttpServletRequest();
        callback.setParameter("state", "high-entropy-state-value");

        assertThat(repository.loadAuthorizationRequest(callback)).isNull();
        assertThat(repository.removeAuthorizationRequest(
                callback, new MockHttpServletResponse())).isNull();
        verifyNoInteractions(jdbc);
    }

    @Test
    void duplicateTransactionCookiesAreRejected() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        var repository = new BffOAuth2AuthorizationRequestRepository(
                jdbc,
                new AesGcmTokenCipher(TEST_KEY, new SecureRandom()),
                new ObjectMapper(),
                "EOP_OIDC_TX",
                false,
                300);
        var callback = new MockHttpServletRequest();
        callback.setParameter("state", "high-entropy-state-value");
        callback.setCookies(
                new jakarta.servlet.http.Cookie("EOP_OIDC_TX", "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"),
                new jakarta.servlet.http.Cookie("EOP_OIDC_TX", "BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB"));

        assertThat(repository.loadAuthorizationRequest(callback)).isNull();
        verifyNoInteractions(jdbc);
    }
}
