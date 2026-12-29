package com.easadv.enterpriseorderplatform.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.oidc.IdTokenClaimNames;

import static org.assertj.core.api.Assertions.assertThat;

class BffOAuth2LoginSecurityConfigurationTest {

    @Test
    void customerSignupIntentOverridesLoginPromptAndIsStoredInEncryptedTransactionAttributes() {
        var resolver = new BffOAuth2LoginSecurityConfiguration()
                .bffAuthorizationRequestResolver(registrations());
        MockHttpServletRequest request = authorizationRequest("/oauth2/authorization/customer-bff");
        request.setParameter("prompt", "create");

        var resolved = resolver.resolve(request);

        assertThat(resolved).isNotNull();
        assertThat(resolved.getAdditionalParameters()).containsEntry("prompt", "create");
        assertThat(resolved.getAuthorizationRequestUri()).contains("prompt=create").doesNotContain("prompt=login");
        assertThat(resolved.getAttributes()).containsEntry(
                BffOAuth2AuthorizationRequestRepository.SIGNUP_INTENT_ATTRIBUTE, Boolean.TRUE);
        assertThat(resolved.getAttributes()).containsKey("code_verifier");
    }

    @Test
    void ordinaryCustomerAndStaffSignInKeepTheLoginPrompt() {
        var resolver = new BffOAuth2LoginSecurityConfiguration()
                .bffAuthorizationRequestResolver(registrations());

        var customer = resolver.resolve(authorizationRequest("/oauth2/authorization/customer-bff"));
        var staff = resolver.resolve(authorizationRequest("/oauth2/authorization/staff-bff"));

        assertThat(customer.getAdditionalParameters()).containsEntry("prompt", "login");
        assertThat(customer.getAuthorizationRequestUri()).contains("prompt=login");
        assertThat(staff.getAdditionalParameters()).containsEntry("prompt", "login");
        assertThat(customer.getAttributes())
                .doesNotContainKey(BffOAuth2AuthorizationRequestRepository.SIGNUP_INTENT_ATTRIBUTE);
    }

    @Test
    void staffRegistrationCannotRequestCustomerSignupPrompt() {
        var resolver = new BffOAuth2LoginSecurityConfiguration()
                .bffAuthorizationRequestResolver(registrations());
        MockHttpServletRequest request = authorizationRequest("/oauth2/authorization/staff-bff");
        request.setParameter("prompt", "create");

        assertThat(resolver.resolve(request)).isNull();
    }

    private static MockHttpServletRequest authorizationRequest(String path) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("GET");
        request.setRequestURI(path);
        request.setServletPath(path);
        return request;
    }

    private static InMemoryClientRegistrationRepository registrations() {
        return new InMemoryClientRegistrationRepository(
                registration("customer-bff", "customer"),
                registration("staff-bff", "staff"));
    }

    private static ClientRegistration registration(String registrationId, String clientId) {
        return ClientRegistration.withRegistrationId(registrationId)
                .clientId(clientId)
                .clientSecret("test-secret")
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("http://localhost:8080/login/oauth2/code/{registrationId}")
                .scope("openid", "profile")
                .authorizationUri("https://issuer.example/authorize")
                .tokenUri("https://issuer.example/token")
                .userInfoUri("https://issuer.example/userinfo")
                .userNameAttributeName(IdTokenClaimNames.SUB)
                .jwkSetUri("https://issuer.example/jwks")
                .clientName(clientId)
                .build();
    }
}
