package com.easadv.enterpriseorderplatform.security;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BffSessionCookieCodecTest {

    private final BffSessionCookieCodec codec =
            new BffSessionCookieCodec("EOP_BFF_SESSION_TEST", false);

    @Test
    void hashesOnlyCanonicalUrlSafe256BitCookieValues() throws Exception {
        byte[] secret = "01234567890123456789012345678901".getBytes(StandardCharsets.UTF_8);
        String value = Base64.getUrlEncoder().withoutPadding().encodeToString(secret);

        byte[] hash = codec.hash(value).orElseThrow();

        assertArrayEquals(MessageDigest.getInstance("SHA-256").digest(secret), hash);
        assertTrue(codec.hash("not-a-cookie").isEmpty());
        assertTrue(codec.hash(value + "=").isEmpty());
        assertTrue(codec.hash("").isEmpty());
    }

    @Test
    void rejectsMissingAndDuplicateSessionCookies() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        assertTrue(codec.hashFrom(request).isEmpty());

        request.setCookies(
                new Cookie(codec.cookieName(), validCookieValue()),
                new Cookie(codec.cookieName(), validCookieValue())
        );
        assertTrue(codec.hashFrom(request).isEmpty());
    }

    @Test
    void readsOnlyTheConfiguredCookieName() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(
                new Cookie("OTHER_COOKIE", validCookieValue()),
                new Cookie(codec.cookieName(), validCookieValue())
        );

        assertTrue(codec.hashFrom(request).isPresent());
    }

    @Test
    void writesHostOnlyHttpOnlyStrictCookieAndCanClearIt() {
        MockHttpServletResponse response = new MockHttpServletResponse();
        codec.write(response, validCookieValue(), Duration.ofHours(1));

        String issued = response.getHeader(HttpHeaders.SET_COOKIE);
        assertNotNull(issued);
        assertTrue(issued.contains("HttpOnly"));
        assertTrue(issued.contains("Path=/"));
        assertTrue(issued.contains("SameSite=Strict"));
        assertFalse(issued.contains("Domain="));
        assertFalse(issued.contains("Secure"));

        codec.clear(response);
        String cleared = List.copyOf(response.getHeaders(HttpHeaders.SET_COOKIE)).get(1);
        assertTrue(cleared.contains("Max-Age=0"));
        assertTrue(cleared.contains("HttpOnly"));
        assertFalse(cleared.contains("Domain="));
    }

    @Test
    void productionHostCookieIsSecureHttpOnlyHostOnlyAndRootScoped() {
        BffSessionCookieCodec production =
                new BffSessionCookieCodec("__Host-eop_bff_session", true);
        MockHttpServletResponse response = new MockHttpServletResponse();

        production.write(response, validCookieValue(), Duration.ofHours(1));

        String issued = response.getHeader(HttpHeaders.SET_COOKIE);
        assertNotNull(issued);
        assertTrue(issued.contains("Secure"));
        assertTrue(issued.contains("HttpOnly"));
        assertTrue(issued.contains("Path=/"));
        assertTrue(issued.contains("SameSite=Strict"));
        assertFalse(issued.contains("Domain="));
    }

    @Test
    void hostPrefixRequiresSecureCookie() {
        assertThrows(IllegalArgumentException.class,
                () -> new BffSessionCookieCodec("__Host-eop_bff_session", false));
        assertDoesNotThrow(
                () -> new BffSessionCookieCodec("__Host-eop_bff_session", true));
    }

    private static String validCookieValue() {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(
                "01234567890123456789012345678901".getBytes(StandardCharsets.UTF_8)
        );
    }
}