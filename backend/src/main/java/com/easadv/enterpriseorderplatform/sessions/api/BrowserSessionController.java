package com.easadv.enterpriseorderplatform.sessions.api;

import com.easadv.enterpriseorderplatform.security.BffSessionCookieCodec;
import com.easadv.enterpriseorderplatform.security.BrowserSessionPrincipal;
import com.easadv.enterpriseorderplatform.sessions.application.BrowserSessionApplicationService;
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
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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

    public BrowserSessionController(BrowserSessionApplicationService sessions, BffSessionCookieCodec cookieCodec) {
        this.sessions = sessions;
        this.cookieCodec = cookieCodec;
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
    public ResponseEntity<BrowserSessionContext> getSession(
            @AuthenticationPrincipal BrowserSessionPrincipal principal, HttpServletRequest request) {
        requirePrincipal(principal);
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
            @AuthenticationPrincipal BrowserSessionPrincipal principal,
            HttpServletRequest request,
            @Valid @RequestBody SelectAccountRequest selection) {
        requirePrincipal(principal);
        if (selection.expectedContextVersion() != principal.contextVersion()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Browser context is stale");
        }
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

    @PostMapping("/logout")
    @SecurityRequirement(name = "bffSessionCookie")
    @Operation(summary = "Revoke the local BFF browser session", description = "Invalidates the opaque application session and clears its cookie. Provider-side Keycloak revocation is a separate lifecycle gate and is not implied by this local operation.")
    public ResponseEntity<Void> logout(
            @AuthenticationPrincipal BrowserSessionPrincipal principal,
            HttpServletRequest request, HttpServletResponse response) {
        requirePrincipal(principal);
        Optional<byte[]> cookieHash = cookieCodec.hashFrom(request);
        try {
            cookieHash.ifPresent(hash -> sessions.revokeLocalBrowserSession(hash, Instant.now()));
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

    private static void requirePrincipal(BrowserSessionPrincipal principal) {
        if (principal == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    }

    public record CsrfTokenResponse(String token, String headerName, String parameterName) { }

    public record SelectAccountRequest(@NotNull UUID accountId, @PositiveOrZero long expectedContextVersion) { }
}
