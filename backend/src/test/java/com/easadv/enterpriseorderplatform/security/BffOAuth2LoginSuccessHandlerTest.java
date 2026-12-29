package com.easadv.enterpriseorderplatform.security;

import com.easadv.enterpriseorderplatform.sessions.application.BrowserSessionApplicationService;
import com.easadv.enterpriseorderplatform.sessions.application.contract.AccountSessionCredentials;
import com.easadv.enterpriseorderplatform.sessions.application.contract.CreatedBrowserSession;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUserAuthority;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BffOAuth2LoginSuccessHandlerTest {

    private static final String CUSTOMER_ISSUER =
            "http://localhost:8081/realms/enterprise-order-platform-customers";
    private static final String CUSTOMER_CLIENT =
            "enterprise-order-platform-bff-customer";
    private static final String SUBJECT = "00000000-0000-0000-0000-000000000123";
    private static final String STAFF_ISSUER =
            "http://localhost:8081/realms/enterprise-order-platform";
    private static final String STAFF_CLIENT = "enterprise-order-platform-bff-staff";

    private BrowserSessionApplicationService browserSessions;
    private OAuth2AuthorizedClientRepository authorizedClients;
    private BffSessionCookieCodec cookieCodec;
    private BffOAuth2LoginSuccessHandler handler;

    @BeforeEach
    void setUp() {
        browserSessions = mock(BrowserSessionApplicationService.class);
        authorizedClients = mock(OAuth2AuthorizedClientRepository.class);
        cookieCodec = new BffSessionCookieCodec("EOP_BFF_SESSION_TEST", false);
        handler = new BffOAuth2LoginSuccessHandler(
                browserSessions,
                authorizedClients,
                cookieCodec,
                CUSTOMER_ISSUER,
                "http://localhost:8081/realms/enterprise-order-platform",
                "EOP_OIDC_TX_TEST",
                false,
                "http://localhost:4200/",
                "http://localhost:4200/auth/customer/verification-return",
                3600
        );
    }

    @Test
    void validatedCustomerCallbackCreatesOpaqueSessionAndRedirectsToFixedFrontendUri() throws Exception {
        Instant now = Instant.now();
        OAuth2AuthenticationToken authentication = authentication(
                CUSTOMER_ISSUER, CUSTOMER_CLIENT, SUBJECT, now, "customer-bff");
        OAuth2AuthorizedClient authorizedClient = authorizedClient(
                CUSTOMER_CLIENT, SUBJECT, now, true);
        when(authorizedClients.loadAuthorizedClient(
                eq("customer-bff"), eq(authentication), any()))
                .thenReturn(authorizedClient);
        when(browserSessions.create(any(AccountSessionCredentials.class), any(Instant.class), any(Duration.class)))
                .thenReturn(new CreatedBrowserSession(
                        java.util.UUID.randomUUID(),
                        java.util.UUID.randomUUID(),
                        "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
                        1
                ));

        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        handler.onAuthenticationSuccess(request, response, authentication);

        assertThat(response.getStatus()).isEqualTo(303);
        assertThat(response.getHeader("Location")).isEqualTo("http://localhost:4200/");
        assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
        String setCookies = String.join(";", response.getHeaders("Set-Cookie"));
        assertThat(setCookies)
                .contains("EOP_BFF_SESSION_TEST=")
                .contains("EOP_OIDC_TX_TEST=")
                .contains("HttpOnly");
        verify(browserSessions).create(any(AccountSessionCredentials.class), any(Instant.class), any(Duration.class));
    }


    @Test
    void validatedStaffCallbackUsesTheStaffIssuerAndClientRegistration() throws Exception {
        Instant now = Instant.now();
        OAuth2AuthenticationToken authentication = authentication(
                STAFF_ISSUER, STAFF_CLIENT, "00000000-0000-0000-0000-000000000456", now, "staff-bff");
        OAuth2AuthorizedClient authorizedClient = authorizedClient(
                STAFF_CLIENT, "00000000-0000-0000-0000-000000000456", now, true);
        when(authorizedClients.loadAuthorizedClient(
                eq("staff-bff"), eq(authentication), any()))
                .thenReturn(authorizedClient);
        when(browserSessions.create(any(AccountSessionCredentials.class), any(Instant.class), any(Duration.class)))
                .thenReturn(new CreatedBrowserSession(
                        java.util.UUID.randomUUID(),
                        java.util.UUID.randomUUID(),
                        "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
                        1
                ));

        MockHttpServletResponse response = new MockHttpServletResponse();
        handler.onAuthenticationSuccess(new MockHttpServletRequest(), response, authentication);

        assertThat(response.getStatus()).isEqualTo(303);
        assertThat(response.getHeader("Location")).isEqualTo("http://localhost:4200/");
        verify(browserSessions).create(any(AccountSessionCredentials.class), any(Instant.class), any(Duration.class));
    }

    @Test
    void validatedCallbackAddsAccountToBoundBrowserSessionWithoutIssuingAnotherCookie() throws Exception {
        Instant now = Instant.now();
        OAuth2AuthenticationToken authentication = authentication(
                STAFF_ISSUER, STAFF_CLIENT, "00000000-0000-0000-0000-000000000789", now, "staff-bff");
        OAuth2AuthorizedClient authorizedClient = authorizedClient(
                STAFF_CLIENT, "00000000-0000-0000-0000-000000000789", now, true);
        when(authorizedClients.loadAuthorizedClient(eq("staff-bff"), eq(authentication), any()))
                .thenReturn(authorizedClient);
        var request = new MockHttpServletRequest();
        byte[] cookieHash = new byte[32];
        cookieHash[0] = 7;
        request.setAttribute(BffOAuth2AuthorizationRequestRepository.CALLBACK_SESSION_COOKIE_HASH_ATTRIBUTE,
                java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(cookieHash));
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(request, response, authentication);

        assertThat(response.getStatus()).isEqualTo(303);
        assertThat(response.getHeader("Location")).isEqualTo("http://localhost:4200/");
        assertThat(String.join(";", response.getHeaders("Set-Cookie")))
                .doesNotContain("EOP_BFF_SESSION_TEST=");
        verify(browserSessions).addAccount(any(byte[].class), any(AccountSessionCredentials.class), any(Instant.class));
        verify(browserSessions, never()).create(any(), any(), any());
    }

    @Test
    void callbackFromUnexpectedIssuerCannotCreateBrowserSession() throws Exception {
        Instant now = Instant.now();
        OAuth2AuthenticationToken authentication = authentication(
                "https://attacker.example/realms/enterprise-order-platform-customers",
                CUSTOMER_CLIENT, SUBJECT, now, "customer-bff");
        when(authorizedClients.loadAuthorizedClient(eq("customer-bff"), eq(authentication), any()))
                .thenReturn(authorizedClient(CUSTOMER_CLIENT, SUBJECT, now, true));

        MockHttpServletResponse response = new MockHttpServletResponse();
        handler.onAuthenticationSuccess(new MockHttpServletRequest(), response, authentication);

        assertThat(response.getStatus()).isEqualTo(401);
        verify(browserSessions, never()).create(any(), any(), any());
    }

    @Test
    void callbackWithoutRefreshTokenCannotCreateBrowserSession() throws Exception {
        Instant now = Instant.now();
        OAuth2AuthenticationToken authentication = authentication(
                CUSTOMER_ISSUER, CUSTOMER_CLIENT, SUBJECT, now, "customer-bff");
        when(authorizedClients.loadAuthorizedClient(eq("customer-bff"), eq(authentication), any()))
                .thenReturn(authorizedClient(CUSTOMER_CLIENT, SUBJECT, now, false));

        MockHttpServletResponse response = new MockHttpServletResponse();
        handler.onAuthenticationSuccess(new MockHttpServletRequest(), response, authentication);

        assertThat(response.getStatus()).isEqualTo(401);
        verify(browserSessions, never()).create(any(), any(), any());
    }

    private static OAuth2AuthenticationToken authentication(
            String issuer,
            String clientId,
            String subject,
            Instant now,
            String registrationId
    ) {
        OidcIdToken idToken = new OidcIdToken(
                "id-token-value",
                now.minusSeconds(30),
                now.plusSeconds(300),
                Map.of(
                        "iss", issuer,
                        "sub", subject,
                        "aud", List.of(clientId),
                        "iat", now.minusSeconds(30),
                        "exp", now.plusSeconds(300),
                        "sid", java.util.UUID.randomUUID().toString()
                )
        );
        var authority = new OidcUserAuthority(idToken);
        var principal = new DefaultOidcUser(List.of(authority), idToken, "sub");
        return new OAuth2AuthenticationToken(
                principal,
                List.of(new SimpleGrantedAuthority("ROLE_USER")),
                registrationId
        );
    }

    private static OAuth2AuthorizedClient authorizedClient(
            String clientId,
            String principalName,
            Instant now,
            boolean includeRefreshToken
    ) {
        ClientRegistration registration = ClientRegistration.withRegistrationId(
                        clientId.equals(STAFF_CLIENT) ? "staff-bff" : "customer-bff")
                .clientId(clientId)
                .clientSecret("not-a-real-secret")
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("http://localhost:8080/login/oauth2/code/customer-bff")
                .scope("openid", "profile", "email")
                .authorizationUri("http://localhost:8081/authorize")
                .tokenUri("http://localhost:8081/token")
                .userInfoUri("http://localhost:8081/userinfo")
                .userNameAttributeName("sub")
                .clientName("BFF test client")
                .build();
        OAuth2AccessToken accessToken = new OAuth2AccessToken(
                OAuth2AccessToken.TokenType.BEARER,
                "access-token-value",
                now.minusSeconds(10),
                now.plusSeconds(240)
        );
        OAuth2RefreshToken refreshToken = includeRefreshToken
                ? new OAuth2RefreshToken("refresh-token-value", now.minusSeconds(10), now.plusSeconds(1800))
                : null;
        return new OAuth2AuthorizedClient(registration, principalName, accessToken, refreshToken);
    }
    @Test
    void signupCallbackRedirectsToCustomerVerificationHandoff() throws Exception {
        Instant now = Instant.now();
        OAuth2AuthenticationToken authentication = authentication(
                CUSTOMER_ISSUER, CUSTOMER_CLIENT, SUBJECT, now, "customer-bff");
        OAuth2AuthorizedClient authorizedClient = authorizedClient(CUSTOMER_CLIENT, SUBJECT, now, true);
        when(authorizedClients.loadAuthorizedClient(eq("customer-bff"), eq(authentication), any()))
                .thenReturn(authorizedClient);
        when(browserSessions.create(any(AccountSessionCredentials.class), any(Instant.class), any(Duration.class)))
                .thenReturn(new CreatedBrowserSession(
                        java.util.UUID.randomUUID(), java.util.UUID.randomUUID(),
                        "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA", 1));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(
                BffOAuth2AuthorizationRequestRepository.CALLBACK_SIGNUP_INTENT_ATTRIBUTE, Boolean.TRUE);
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(request, response, authentication);

        assertThat(response.getStatus()).isEqualTo(303);
        assertThat(response.getHeader("Location"))
                .isEqualTo("http://localhost:4200/auth/customer/verification-return");
    }


    @Test
    void signupEnrollmentSelectsTheNewCustomerIdentityBeforeRedirecting() throws Exception {
        Instant now = Instant.now();
        OAuth2AuthenticationToken authentication = authentication(
                CUSTOMER_ISSUER, CUSTOMER_CLIENT, SUBJECT, now, "customer-bff");
        OAuth2AuthorizedClient authorizedClient = authorizedClient(CUSTOMER_CLIENT, SUBJECT, now, true);
        when(authorizedClients.loadAuthorizedClient(eq("customer-bff"), eq(authentication), any()))
                .thenReturn(authorizedClient);

        UUID newAccountId = UUID.randomUUID();
        UUID browserId = UUID.randomUUID();
        UUID priorActiveAccountId = UUID.randomUUID();
        when(browserSessions.addAccount(any(byte[].class), any(AccountSessionCredentials.class), any(Instant.class)))
                .thenReturn(newAccountId);
        when(browserSessions.findBrowserSessionForEnrollment(any(byte[].class), any(Instant.class)))
                .thenReturn(Optional.of(new BrowserSessionRecord(
                        browserId, new byte[32], priorActiveAccountId, 8,
                        now.minusSeconds(60), now.minusSeconds(30), now.plusSeconds(3600), null)));
        when(browserSessions.selectActiveAccount(any(byte[].class), eq(newAccountId), eq(8L), any(Instant.class)))
                .thenReturn(true);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(
                BffOAuth2AuthorizationRequestRepository.CALLBACK_SESSION_COOKIE_HASH_ATTRIBUTE,
                Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[32]));
        request.setAttribute(
                BffOAuth2AuthorizationRequestRepository.CALLBACK_SIGNUP_INTENT_ATTRIBUTE, Boolean.TRUE);
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(request, response, authentication);

        assertThat(response.getStatus()).isEqualTo(303);
        assertThat(response.getHeader("Location"))
                .isEqualTo("http://localhost:4200/auth/customer/verification-return");
        verify(browserSessions).selectActiveAccount(any(byte[].class), eq(newAccountId), eq(8L), any(Instant.class));
    }


}
