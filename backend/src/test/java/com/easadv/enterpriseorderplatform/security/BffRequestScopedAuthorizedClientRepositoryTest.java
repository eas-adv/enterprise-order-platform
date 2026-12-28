package com.easadv.enterpriseorderplatform.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.registration.ClientRegistration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BffRequestScopedAuthorizedClientRepositoryTest {

    private final BffRequestScopedAuthorizedClientRepository repository =
            new BffRequestScopedAuthorizedClientRepository();

    @Test
    void authorizedClientIsAvailableOnlyInsideTheSameRequestAndPrincipal() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        Authentication principal = principal("customer-user");
        OAuth2AuthorizedClient authorizedClient = authorizedClient("customer-bff", "customer-user");

        repository.saveAuthorizedClient(authorizedClient, principal, request, response);

        assertThat(repository.<OAuth2AuthorizedClient>loadAuthorizedClient("customer-bff", principal, request))
                .isSameAs(authorizedClient);
        assertThat(request.getSession(false)).isNull();

        Authentication anotherPrincipal = principal("another-user");
        assertThat(repository.<OAuth2AuthorizedClient>loadAuthorizedClient("customer-bff", anotherPrincipal, request))
                .isNull();

        MockHttpServletRequest anotherRequest = new MockHttpServletRequest();
        assertThat(repository.<OAuth2AuthorizedClient>loadAuthorizedClient("customer-bff", principal, anotherRequest))
                .isNull();
        assertThat(anotherRequest.getSession(false)).isNull();
    }

    @Test
    void removingAuthorizedClientErasesTheRequestScopedReference() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        Authentication principal = principal("customer-user");
        OAuth2AuthorizedClient authorizedClient = authorizedClient("customer-bff", "customer-user");

        repository.saveAuthorizedClient(
                authorizedClient, principal, request, new MockHttpServletResponse());
        repository.removeAuthorizedClient(
                "customer-bff", principal, request, new MockHttpServletResponse());

        assertThat(repository.<OAuth2AuthorizedClient>loadAuthorizedClient("customer-bff", principal, request)).isNull();
        assertThat(request.getSession(false)).isNull();
    }

    @Test
    void saveRejectsAnAuthorizedClientOwnedByAnotherPrincipal() {
        MockHttpServletRequest request = new MockHttpServletRequest();

        assertThatThrownBy(() -> repository.saveAuthorizedClient(
                authorizedClient("customer-bff", "client-owner"),
                principal("different-principal"),
                request,
                new MockHttpServletResponse()))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(request.getSession(false)).isNull();
    }

    @Test
    void oneCallbackRequestCannotBeReassignedToAnotherPrincipal() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        repository.saveAuthorizedClient(
                authorizedClient("customer-bff", "first-user"),
                principal("first-user"),
                request,
                new MockHttpServletResponse());

        assertThatThrownBy(() -> repository.saveAuthorizedClient(
                authorizedClient("staff-bff", "second-user"),
                principal("second-user"),
                request,
                new MockHttpServletResponse()))
                .isInstanceOf(IllegalStateException.class);
    }

    private static Authentication principal(String name) {
        Authentication authentication = mock(Authentication.class);
        when(authentication.isAuthenticated()).thenReturn(true);
        when(authentication.getName()).thenReturn(name);
        return authentication;
    }

    private static OAuth2AuthorizedClient authorizedClient(String registrationId, String principalName) {
        ClientRegistration registration = mock(ClientRegistration.class);
        when(registration.getRegistrationId()).thenReturn(registrationId);

        OAuth2AuthorizedClient authorizedClient = mock(OAuth2AuthorizedClient.class);
        when(authorizedClient.getClientRegistration()).thenReturn(registration);
        when(authorizedClient.getPrincipalName()).thenReturn(principalName);
        return authorizedClient;
    }
}
