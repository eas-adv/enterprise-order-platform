package com.easadv.enterpriseorderplatform.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * Holds an OAuth2 authorized client only for the lifetime of the current servlet request.
 *
 * <p>The authorization-code callback must hand the freshly exchanged tokens to the
 * BFF success handler without placing them in an HTTP session, process-wide cache,
 * or the default authorized-client service. The success handler is responsible for
 * validating the tokens and transferring them to encrypted browser-session storage.</p>
 */
@Component
@ConditionalOnProperty(prefix = "app.bff", name = "enabled", havingValue = "true")
@ConditionalOnProperty(prefix = "app.bff.oauth2-client", name = "enabled", havingValue = "true")
public final class BffRequestScopedAuthorizedClientRepository
        implements OAuth2AuthorizedClientRepository {

    private static final String REQUEST_ATTRIBUTE =
            BffRequestScopedAuthorizedClientRepository.class.getName() + ".AUTHORIZED_CLIENTS";

    @Override
    public <T extends OAuth2AuthorizedClient> T loadAuthorizedClient(
            String clientRegistrationId,
            Authentication principal,
            HttpServletRequest request
    ) {
        if (clientRegistrationId == null || principal == null || request == null
                || !principal.isAuthenticated()) {
            return null;
        }

        RequestClients requestClients = requestClients(request, false);
        if (requestClients == null || !principal.getName().equals(requestClients.principalName)) {
            return null;
        }

        @SuppressWarnings("unchecked")
        T authorizedClient = (T) requestClients.clients.get(clientRegistrationId);
        return authorizedClient;
    }

    @Override
    public void saveAuthorizedClient(
            OAuth2AuthorizedClient authorizedClient,
            Authentication principal,
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        if (authorizedClient == null || principal == null || request == null
                || !principal.isAuthenticated()
                || !principal.getName().equals(authorizedClient.getPrincipalName())) {
            throw new IllegalArgumentException("An authenticated matching principal and authorized client are required");
        }

        RequestClients requestClients = requestClients(request, true);
        if (requestClients.principalName != null
                && !requestClients.principalName.equals(principal.getName())) {
            throw new IllegalStateException("A different principal already owns this callback request");
        }

        requestClients.principalName = principal.getName();
        requestClients.clients.put(authorizedClient.getClientRegistration().getRegistrationId(),
                authorizedClient);
    }

    @Override
    public void removeAuthorizedClient(
            String clientRegistrationId,
            Authentication principal,
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        if (clientRegistrationId == null || principal == null || request == null) {
            return;
        }

        RequestClients requestClients = requestClients(request, false);
        if (requestClients == null || !principal.getName().equals(requestClients.principalName)) {
            return;
        }

        requestClients.clients.remove(clientRegistrationId);
        if (requestClients.clients.isEmpty()) {
            request.removeAttribute(REQUEST_ATTRIBUTE);
        }
    }

    private static RequestClients requestClients(HttpServletRequest request, boolean create) {
        Object existing = request.getAttribute(REQUEST_ATTRIBUTE);
        if (existing instanceof RequestClients requestClients) {
            return requestClients;
        }
        if (existing != null) {
            throw new IllegalStateException("Unexpected request-scoped authorized-client attribute");
        }
        if (!create) {
            return null;
        }

        RequestClients requestClients = new RequestClients();
        request.setAttribute(REQUEST_ATTRIBUTE, requestClients);
        return requestClients;
    }

    private static final class RequestClients {
        private final Map<String, OAuth2AuthorizedClient> clients = new HashMap<>();
        private String principalName;
    }
}
