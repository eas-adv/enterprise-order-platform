package com.easadv.enterpriseorderplatform.security;

import com.easadv.enterpriseorderplatform.sessions.api.BrowserSessionCookie;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Encodes and validates the opaque BFF browser-session cookie.
 *
 * <p>The raw cookie is accepted only at this HTTP boundary. Persistence and
 * application services receive its SHA-256 digest, never the raw value.</p>
 */
public final class BffSessionCookieCodec implements BrowserSessionCookie {

    private static final int SECRET_BYTES = 32;
    private static final int ENCODED_LENGTH = 43;
    private static final Pattern COOKIE_VALUE =
            Pattern.compile("[A-Za-z0-9_-]{" + ENCODED_LENGTH + "}");
    private static final Pattern COOKIE_NAME =
            Pattern.compile("[!#$%&'*+.^_`|~0-9A-Za-z-]+");

    private final String cookieName;
    private final boolean secure;

    public BffSessionCookieCodec(String cookieName, boolean secure) {
        if (cookieName == null || !COOKIE_NAME.matcher(cookieName).matches()) {
            throw new IllegalArgumentException("BFF session cookie name is invalid");
        }
        if (cookieName.startsWith("__Host-") && !secure) {
            throw new IllegalArgumentException("__Host- cookies must be Secure");
        }
        this.cookieName = cookieName;
        this.secure = secure;
    }

    @Override
    public Optional<byte[]> hashFrom(HttpServletRequest request) {
        if (request == null) {
            return Optional.empty();
        }
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return Optional.empty();
        }

        String value = null;
        int matches = 0;
        for (Cookie cookie : cookies) {
            if (cookieName.equals(cookie.getName())) {
                matches++;
                if (matches > 1) {
                    return Optional.empty();
                }
                value = cookie.getValue();
            }
        }
        return hash(value);
    }

    public Optional<byte[]> hash(String cookieValue) {
        if (cookieValue == null || !COOKIE_VALUE.matcher(cookieValue).matches()) {
            return Optional.empty();
        }

        final byte[] secret;
        try {
            secret = Base64.getUrlDecoder().decode(cookieValue);
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }

        try {
            if (secret.length != SECRET_BYTES
                    || !Base64.getUrlEncoder().withoutPadding()
                            .encodeToString(secret).equals(cookieValue)) {
                return Optional.empty();
            }
            return Optional.of(MessageDigest.getInstance("SHA-256").digest(secret));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        } finally {
            Arrays.fill(secret, (byte) 0);
        }
    }

    /**
     * Adds a host-only, HttpOnly session cookie. No Domain attribute is emitted.
     * The caller must provide the remaining lifetime of the persisted session.
     */
    public void write(HttpServletResponse response, String cookieValue, Duration maxAge) {
        Optional<byte[]> validatedHash = hash(cookieValue);
        if (response == null || maxAge == null || maxAge.isNegative() || maxAge.isZero()
                || validatedHash.isEmpty()) {
            validatedHash.ifPresent(hash -> Arrays.fill(hash, (byte) 0));
            throw new IllegalArgumentException("Invalid BFF session cookie response");
        }
        Arrays.fill(validatedHash.orElseThrow(), (byte) 0);

        ResponseCookie cookie = ResponseCookie.from(cookieName, cookieValue)
                .httpOnly(true)
                .secure(secure)
                .path("/")
                .sameSite("Strict")
                .maxAge(maxAge)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    @Override
    public void clear(HttpServletResponse response) {
        if (response == null) {
            throw new IllegalArgumentException("HTTP response is required");
        }
        ResponseCookie cookie = ResponseCookie.from(cookieName, "")
                .httpOnly(true)
                .secure(secure)
                .path("/")
                .sameSite("Strict")
                .maxAge(Duration.ZERO)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    public String cookieName() {
        return cookieName;
    }
}