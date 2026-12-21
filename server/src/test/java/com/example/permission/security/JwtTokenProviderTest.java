package com.example.permission.security;

import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class JwtTokenProviderTest {

    private JwtTokenProvider provider;

    @BeforeEach
    void setUp() {
        provider = new JwtTokenProvider();
        ReflectionTestUtils.setField(provider, "secret",
                "unit-test-secret-key-with-at-least-32-bytes-123456");
        ReflectionTestUtils.setField(provider, "expireSeconds", 60L);
    }

    @Test
    void shouldCreateAndParseToken() {
        JwtTokenProvider.TokenInfo info = provider.createToken(42L);
        assertNotNull(info.getToken());
        assertNotNull(info.getJti());

        Claims claims = provider.parse(info.getToken());
        assertNotNull(claims);
        assertEquals("42", claims.getSubject());
        assertEquals(info.getJti(), claims.getId());
    }

    @Test
    void shouldReturnNullForTamperedOrMalformedToken() {
        JwtTokenProvider.TokenInfo info = provider.createToken(1L);
        assertNull(provider.parse(info.getToken() + "tampered"));
        assertNull(provider.parse("not-a-jwt"));
        assertNull(provider.parse(""));
        assertNull(provider.parse(null));
    }

    @Test
    void shouldDeriveKeyForShortSecret() {
        ReflectionTestUtils.setField(provider, "secret", "short-secret");
        JwtTokenProvider.TokenInfo info = provider.createToken(7L);
        Claims claims = provider.parse(info.getToken());
        assertNotNull(claims);
        assertEquals("7", claims.getSubject());
    }
}
