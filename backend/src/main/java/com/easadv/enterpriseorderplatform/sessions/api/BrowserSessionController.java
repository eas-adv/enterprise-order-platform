package com.easadv.enterpriseorderplatform.sessions.api;

import com.easadv.enterpriseorderplatform.security.BffSessionCookieCodec;
import com.easadv.enterpriseorderplatform.sessions.application.BrowserSessionApplicationService;
import com.easadv.enterpriseorderplatform.sessions.application.BrowserAccountLifecycleService;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;

/** HTTP boundary for the opaque-cookie BFF browser session. */
@RestController
@RequestMapping("/bff")
@Tag(name = "BFF Browser Session", description = "Cookie-authenticated browser context and active-account operations.")
@ConditionalOnProperty(prefix = "app.bff", name = "enabled", havingValue = "true")
public class BrowserSessionController {

    private final BrowserSessionApplicationService sessions;
    private final BffSessionCookieCodec cookieCodec;
    private final BrowserAccountLifecycleService accountLifecycle;

    public BrowserSessionController(
            BrowserSessionApplicationService sessions,
            BffSessionCookieCodec cookieCodec,
            BrowserAccountLifecycleService accountLifecycle
    ) {
        this.sessions = sessions;
        this.cookieCodec = cookieCodec;
        this.accountLifecycle = accountLifecycle;
    }

    @GetMapping("/csrf")
    @Operation(summary = "Obtain the BFF CSRF token", description = "Materializes the CSRF cookie for the Angular XSRF interceptor. Does not require an authenticated browser session.")
    public CsrfTokenResponse csrf(CsrfToken csrfToken, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return new CsrfTokenResponse(csrfToken.getToken(), csrfToken.getHeaderName(), csrfToken.getParameterName());
    }

    @GetMapping("/session")
    @SecurityRequirement(name = "bffSessionCookie")
    @Operation(summary = "Get the authoritative browser session context", description = "Returns the active account, context version and non-secret metadata for registered accounts. Tokens and provider subject identifiers are never exposed.")
    public ResponseEntity<BrowserSessionContext> getSession(HttpServletRequest request) {
        byte[] cookieHash = requireCookieHash(request);
        try {
            BrowserSessionContext context = sessions.getContext(cookieHash, Instant.now())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(context);
        } finally {
            Arrays.fill(cookieHash, (byte) 0);
        }
    }

    @PostMapping("/accounts/select")
    @SecurityRequirement(name = "bffSessionCookie")
    @Operation(summary = "Select the globally active account", description = "Uses optimistic context-version control. A stale tab receives HTTP 409 and must reload the authoritative session context.")
    public ResponseEntity<BrowserSessionContext> selectAccount(
            HttpServletRequest request,
            @Valid @RequestBody SelectAccountRequest selection) {
        byte[] cookieHash = requireCookieHash(request);
        try {
            boolean selected = sessions.selectActiveAccount(
                    cookieHash, selection.accountId(), selection.expectedContextVersion(), Instant.now());
            if (!selected) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Account selection is stale or unavailable");
            }
            BrowserSessionContext context = sessions.getContext(cookieHash, Instant.now())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(context);
        } finally {
            Arrays.fill(cookieHash, (byte) 0);
        }
    }

    @PostMapping("/accounts/authorize")
    @SecurityRequirement(name = "bffSessionCookie")
    @Operation(summary = "Begin adding another authenticated account", description = "Requires a valid browser-session cookie and CSRF token. Returns the same-origin authorization path for the allowlisted Customer or Staff OIDC endpoint; the browser then performs a top-level navigation and interactive login.")
    public ResponseEntity<AuthorizationStartResponse> authorizeAccount(
            @Valid @RequestBody AccountAuthorizationRequest enrollment,
            HttpServletRequest request
    ) {
        byte[] cookieHash = requireCookieHash(request);
        try {
            if (sessions.findBrowserSessionForEnrollment(cookieHash, Instant.now()).isEmpty()) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
            }
            String intent = request.getParameter("intent");
            if (intent != null && !intent.equals("SIGN_IN") && !intent.equals("SIGN_UP")) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported account authorization intent");
            }
            if ("SIGN_UP".equals(intent) && enrollment.realm() != AccountRealm.CUSTOMER) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Self-registration is available only for customer accounts");
            }
            String registrationId = switch (enrollment.realm()) {
                case CUSTOMER -> "customer-bff";
                case STAFF -> "staff-bff";
            };
            String authorizationPath = "/oauth2/authorization/" + registrationId
                    + ("SIGN_UP".equals(intent) ? "?prompt=create" : "");
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(new AuthorizationStartResponse(authorizationPath));
        } finally {
            Arrays.fill(cookieHash, (byte) 0);
        }
    }

    @DeleteMapping("/accounts/{accountId}")
    @SecurityRequirement(name = "bffSessionCookie")
    @Operation(summary = "Remove one registered account", description = "Immediately disables the account in this browser session and queues exact provider-session revocation. The account and encrypted tokens are deleted only after Keycloak confirms that the targeted session is absent.")
    public ResponseEntity<BrowserSessionContext> removeAccount(
            @PathVariable("accountId") UUID accountId,
            @RequestHeader("X-EOP-Context-Version") long expectedContextVersion,
            HttpServletRequest request) {
        byte[] cookieHash = requireCookieHash(request);
        try {
            Instant now = Instant.now();
            boolean queued;
            try {
                queued = accountLifecycle.removeAccount(cookieHash, accountId, expectedContextVersion, now);
            } catch (BrowserAccountLifecycleService.StaleBrowserSessionContextException stale) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Browser account context changed");
            } catch (BrowserAccountLifecycleService.ProviderRevocationUnavailableException unavailable) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Targeted provider-session revocation is not configured");
            }
            BrowserSessionContext context = sessions.getContext(cookieHash, Instant.now())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
            boolean alreadyPending = context.accounts().stream().anyMatch(account ->
                    account.accountId().equals(accountId) && "REVOCATION_PENDING".equals(account.status()));
            if (!queued && !alreadyPending) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Account is not registered in this browser session");
            }
            return ResponseEntity.status(HttpStatus.ACCEPTED)
                    .cacheControl(CacheControl.noStore()).body(context);
        } finally {
            Arrays.fill(cookieHash, (byte) 0);
        }
    }

    @PostMapping("/logout")
    @SecurityRequirement(name = "bffSessionCookie")
    @Operation(summary = "Revoke the local BFF browser session", description = "Immediately invalidates the local browser session and cookie, marks all accounts pending, and queues exact provider-session cleanup. Provider-side deletion completes asynchronously after Keycloak confirms the targeted sessions are absent.")
    public ResponseEntity<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        Optional<byte[]> cookieHash = cookieCodec.hashFrom(request);
        try {
            cookieHash.ifPresent(hash -> accountLifecycle.logoutAll(hash, Instant.now()));
        } finally {
            cookieHash.ifPresent(hash -> Arrays.fill(hash, (byte) 0));
            cookieCodec.clear(response);
        }
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    private byte[] requireCookieHash(HttpServletRequest request) {
        return cookieCodec.hashFrom(request)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    public record AuthorizationStartResponse(String authorizationPath) { }

    public record CsrfTokenResponse(String token, String headerName, String parameterName) { }

    public enum AccountRealm { CUSTOMER, STAFF }

    public record AccountAuthorizationRequest(@NotNull AccountRealm realm) { }

    public record SelectAccountRequest(@NotNull UUID accountId, @PositiveOrZero long expectedContextVersion) { }
}
