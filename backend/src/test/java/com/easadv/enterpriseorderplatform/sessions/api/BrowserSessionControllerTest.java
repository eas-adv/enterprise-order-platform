package com.easadv.enterpriseorderplatform.sessions.api;

import com.easadv.enterpriseorderplatform.security.BffSessionCookieCodec;
import com.easadv.enterpriseorderplatform.sessions.application.BrowserSessionApplicationService;
import com.easadv.enterpriseorderplatform.sessions.application.BrowserAccountLifecycleService;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionAccount;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionContext;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRecord;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BrowserSessionControllerTest {
    private static final String COOKIE_NAME = "EOP_BFF_SESSION_TEST";
    private static final String COOKIE_VALUE = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";

    @Test
    void csrfEndpointMaterializesAndReturnsOnlyTheCsrfToken() {
        BrowserSessionController controller = controller(mock(BrowserSessionApplicationService.class));
        CsrfToken csrf = mock(CsrfToken.class);
        when(csrf.getToken()).thenReturn("csrf-value");
        when(csrf.getHeaderName()).thenReturn("X-XSRF-TOKEN");
        when(csrf.getParameterName()).thenReturn("_csrf");
        MockHttpServletResponse response = new MockHttpServletResponse();

        var result = controller.csrf(csrf, response);

        assertThat(result.token()).isEqualTo("csrf-value");
        assertThat(result.headerName()).isEqualTo("X-XSRF-TOKEN");
        assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
    }

    @Test
    void sessionEndpointReturnsAuthoritativeContextWithoutExposingCookie() {
        BrowserSessionApplicationService sessions = mock(BrowserSessionApplicationService.class);
        BrowserSessionController controller = controller(sessions);
        UUID browserId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        BrowserSessionContext context = context(browserId, accountId);
        when(sessions.getContext(any(byte[].class), any(Instant.class))).thenReturn(Optional.of(context));

        var response = controller.getSession(request());

        assertThat(response.getBody()).isEqualTo(context);
        assertThat(response.getHeaders().getCacheControl()).contains("no-store");
    }

    @Test
    void accountAuthorizationRequiresAValidBrowserSessionAndRedirectsToTheSelectedRealm() {
        BrowserSessionApplicationService sessions = mock(BrowserSessionApplicationService.class);
        BrowserSessionController controller = controller(sessions);
        Instant now = Instant.now();
        when(sessions.findBrowserSessionForEnrollment(any(byte[].class), any(Instant.class)))
                .thenReturn(Optional.of(new BrowserSessionRecord(
                        UUID.randomUUID(), new byte[32], UUID.randomUUID(), 3,
                        now.minusSeconds(60), now.minusSeconds(30), now.plusSeconds(3600), null)));

        var response = controller.authorizeAccount(
                new BrowserSessionController.AccountAuthorizationRequest(
                        BrowserSessionController.AccountRealm.STAFF), request());

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody().authorizationPath())
                .isEqualTo("/oauth2/authorization/staff-bff");
        assertThat(response.getHeaders().getCacheControl()).contains("no-store");
    }

    @Test
    void staleTabCannotSelectAnAccount() {
        BrowserSessionApplicationService sessions = mock(BrowserSessionApplicationService.class);
        BrowserSessionController controller = controller(sessions);
        when(sessions.selectActiveAccount(any(byte[].class), any(UUID.class), anyLong(), any(Instant.class)))
                .thenReturn(false);

        assertThatThrownBy(() -> controller.selectAccount(
                request(), new BrowserSessionController.SelectAccountRequest(UUID.randomUUID(), 4)))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void accountRemovalQueuesProviderRevocationAndReturnsAcceptedContext() {
        BrowserSessionApplicationService sessions = mock(BrowserSessionApplicationService.class);
        BrowserAccountLifecycleService lifecycle = mock(BrowserAccountLifecycleService.class);
        BrowserSessionController controller = new BrowserSessionController(
                sessions, new BffSessionCookieCodec(COOKIE_NAME, false), lifecycle);
        UUID browserId = UUID.randomUUID();
        UUID activeAccountId = UUID.randomUUID();
        UUID removedAccountId = UUID.randomUUID();
        BrowserSessionContext context = new BrowserSessionContext(browserId, activeAccountId, 5,
                Instant.now().plusSeconds(3600), List.of(
                new BrowserSessionAccount(activeAccountId, "https://issuer.example/realms/staff",
                        "staff", "ACTIVE", Instant.now().minusSeconds(10),
                        Instant.now().plusSeconds(300), true),
                new BrowserSessionAccount(removedAccountId, "https://issuer.example/realms/staff",
                        "staff", "REVOCATION_PENDING", Instant.now().minusSeconds(20),
                        Instant.now().plusSeconds(300), false)));
        when(lifecycle.removeAccount(any(byte[].class), eq(removedAccountId), eq(4L), any(Instant.class))).thenReturn(true);
        when(sessions.getContext(any(byte[].class), any(Instant.class))).thenReturn(Optional.of(context));

        var response = controller.removeAccount(removedAccountId, 4L, request());

        assertThat(response.getStatusCode().value()).isEqualTo(202);
        assertThat(response.getBody().accounts()).hasSize(2);
        verify(lifecycle).removeAccount(any(byte[].class), eq(removedAccountId), eq(4L), any(Instant.class));
    }

    @Test
    void logoutRevokesLocalSessionAndClearsTheOpaqueCookie() {
        BrowserSessionApplicationService sessions = mock(BrowserSessionApplicationService.class);
        BrowserAccountLifecycleService lifecycle = mock(BrowserAccountLifecycleService.class);
        BrowserSessionController controller = new BrowserSessionController(
                sessions, new BffSessionCookieCodec(COOKIE_NAME, false), lifecycle);
        when(lifecycle.logoutAll(any(byte[].class), any(Instant.class))).thenReturn(true);
        MockHttpServletResponse response = new MockHttpServletResponse();

        controller.logout(request(), response);

        verify(lifecycle).logoutAll(any(byte[].class), any(Instant.class));
        assertThat(response.getHeaders("Set-Cookie").toString()).contains(COOKIE_NAME).contains("Max-Age=0");
    }

    private static BrowserSessionContext context(UUID browserId, UUID accountId) {
        return new BrowserSessionContext(browserId, accountId, 4, Instant.now().plusSeconds(3600),
                List.of(new BrowserSessionAccount(accountId, "https://issuer.example/realms/staff",
                        "staff", "ACTIVE", Instant.now().minusSeconds(10),
                        Instant.now().plusSeconds(300), true)));
    }

    private static BrowserSessionController controller(BrowserSessionApplicationService sessions) {
        return new BrowserSessionController(sessions, new BffSessionCookieCodec(COOKIE_NAME, false), mock(BrowserAccountLifecycleService.class));
    }

    private static MockHttpServletRequest request() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(COOKIE_NAME, COOKIE_VALUE));
        return request;
    }
    @Test
    void customerSignupIntentUsesTheKeycloakRegistrationPrompt() {
        BrowserSessionApplicationService sessions = mock(BrowserSessionApplicationService.class);
        BrowserSessionController controller = controller(sessions);
        Instant now = Instant.now();
        when(sessions.findBrowserSessionForEnrollment(any(byte[].class), any(Instant.class)))
                .thenReturn(Optional.of(new BrowserSessionRecord(
                        UUID.randomUUID(), new byte[32], UUID.randomUUID(), 3,
                        now.minusSeconds(60), now.minusSeconds(30), now.plusSeconds(3600), null)));
        MockHttpServletRequest signupRequest = request();
        signupRequest.setParameter("intent", "SIGN_UP");

        var response = controller.authorizeAccount(
                new BrowserSessionController.AccountAuthorizationRequest(
                        BrowserSessionController.AccountRealm.CUSTOMER), signupRequest);

        assertThat(response.getBody().authorizationPath())
                .isEqualTo("/oauth2/authorization/customer-bff?prompt=create");
    }

    @Test
    void signupIntentIsRejectedForStaffRealm() {
        BrowserSessionApplicationService sessions = mock(BrowserSessionApplicationService.class);
        BrowserSessionController controller = controller(sessions);
        Instant now = Instant.now();
        when(sessions.findBrowserSessionForEnrollment(any(byte[].class), any(Instant.class)))
                .thenReturn(Optional.of(new BrowserSessionRecord(
                        UUID.randomUUID(), new byte[32], UUID.randomUUID(), 3,
                        now.minusSeconds(60), now.minusSeconds(30), now.plusSeconds(3600), null)));
        MockHttpServletRequest signupRequest = request();
        signupRequest.setParameter("intent", "SIGN_UP");

        assertThatThrownBy(() -> controller.authorizeAccount(
                new BrowserSessionController.AccountAuthorizationRequest(
                        BrowserSessionController.AccountRealm.STAFF), signupRequest))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    }


}
