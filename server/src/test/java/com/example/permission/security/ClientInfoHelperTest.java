package com.example.permission.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClientInfoHelperTest {

    @BeforeEach
    void setUp() {
        new ClientInfoHelper().setTrustedProxies("127.0.0.1,::1");
    }

    @Test
    void shouldIgnoreForwardedHeaderFromUntrustedSource() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("198.51.100.20");
        request.addHeader("X-Forwarded-For", "203.0.113.9");
        assertEquals("198.51.100.20", ClientInfoHelper.getClientIp(request));
    }

    @Test
    void shouldUseLastForwardedAddressAppendedByTrustedProxy() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Forwarded-For", "203.0.113.9, 198.51.100.7");
        assertEquals("198.51.100.7", ClientInfoHelper.getClientIp(request));
    }

    @Test
    void shouldFallBackToRemoteAddressWhenForwardedHeaderMissing() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        assertEquals("127.0.0.1", ClientInfoHelper.getClientIp(request));
    }
}
