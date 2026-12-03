package com.kdmm.secretsanta.security;

import com.kdmm.secretsanta.i18n.ApiMessages;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class RateLimitFilterIpTest {

    private final RateLimitFilter filter = new RateLimitFilter(
            new RateLimiter(), mock(ApiMessages.class), true,
            5, 10, 3, 20, 10, 5, 5, 10);

    @Test
    void usesTheLastForwardedHop() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Forwarded-For", "1.2.3.4, 5.6.7.8");

        assertThat(filter.clientIp(request)).isEqualTo("5.6.7.8");
    }

    @Test
    void fallsBackToRemoteAddressWhenHeaderIsMissing() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1");

        assertThat(filter.clientIp(request)).isEqualTo("10.0.0.1");
    }

    @Test
    void fallsBackToRemoteAddressWhenHeaderIsMalformed() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Forwarded-For", "1.2.3.4, not-an-ip");

        assertThat(filter.clientIp(request)).isEqualTo("10.0.0.1");
    }

    @Test
    void acceptsIpv6Literals() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Forwarded-For", "2001:db8::1");

        assertThat(filter.clientIp(request)).isEqualTo("2001:db8::1");
    }
}
