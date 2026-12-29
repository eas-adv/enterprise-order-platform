package com.easadv.enterpriseorderplatform.sessions.api;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.util.Optional;

/**
 * HTTP boundary contract for resolving and clearing the opaque browser-session cookie.
 *
 * <p>The sessions API depends on this contract rather than on the security
 * module's concrete cookie implementation.</p>
 */
public interface BrowserSessionCookie {

    Optional<byte[]> hashFrom(HttpServletRequest request);

    void clear(HttpServletResponse response);
}
