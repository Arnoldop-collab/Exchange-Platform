package com.exchange.core.identity.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RefreshTokensTest {

    @Test
    void generatesUrlSafeOpaqueTokens() {
        String a = RefreshTokens.generatePlain();
        String b = RefreshTokens.generatePlain();
        assertNotEquals(a, b);
        assertTrue(a.length() >= 40);
        assertTrue(a.matches("[A-Za-z0-9_-]+"));
    }

    @Test
    void sha256IsStableHex() {
        String h = RefreshTokens.sha256Hex("abc");
        assertEquals(64, h.length());
        assertEquals(h, RefreshTokens.sha256Hex("abc"));
        assertNotEquals(h, RefreshTokens.sha256Hex("abcd"));
    }
}
