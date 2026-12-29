package com.easadv.enterpriseorderplatform.security;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

class BffRequestOriginFilterTest {

    @Test
    void allowsSameOriginAuthorizationNavigation() throws Exception {
        BffRequestOriginFilter filter = new BffRequestOriginFilter("http://localhost:4200", true);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/oauth2/authorization/staff-bff");
        request.setServletPath("/oauth2/authorization/staff-bff");
        request.addHeader("Referer", "http://localhost:4200/");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean invoked = new AtomicBoolean();

        filter.doFilter(request, response, (req, res) -> invoked.set(true));

        assertThat(invoked).isTrue();
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void rejectsCrossOriginAuthorizationNavigation() throws Exception {
        BffRequestOriginFilter filter = new BffRequestOriginFilter("http://localhost:4200", true);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/oauth2/authorization/staff-bff");
        request.setServletPath("/oauth2/authorization/staff-bff");
        request.addHeader("Referer", "https://attacker.example/");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean invoked = new AtomicBoolean();

        filter.doFilter(request, response, (req, res) -> invoked.set(true));

        assertThat(invoked).isFalse();
        assertThat(response.getStatus()).isEqualTo(403);
    }

    @Test
    void doesNotApplyAuthorizationNavigationOriginRuleToTheOidcCallback() throws Exception {
        BffRequestOriginFilter filter = new BffRequestOriginFilter("http://localhost:4200", true);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/login/oauth2/code/staff-bff");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean invoked = new AtomicBoolean();

        filter.doFilter(request, response, (req, res) -> invoked.set(true));

        assertThat(invoked).isTrue();
    }
}
