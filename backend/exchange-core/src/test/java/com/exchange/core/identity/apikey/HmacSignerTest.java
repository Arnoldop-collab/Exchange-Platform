package com.exchange.core.identity.apikey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HmacSignerTest {

    @Test
    void signsDeterministically() {
        String payload = HmacSigner.payload("1700000000000", "POST", "/api/v1/order", "{\"symbol\":\"BTCUSDT\"}");
        String a = HmacSigner.signHex("secret-one", payload);
        String b = HmacSigner.signHex("secret-one", payload);
        assertEquals(a, b);
        assertEquals(64, a.length());
    }

    @Test
    void differentSecretsDifferentSignatures() {
        String payload = HmacSigner.payload("1", "GET", "/api/v1/balances", "");
        assertFalse(HmacSigner.signHex("a", payload).equals(HmacSigner.signHex("b", payload)));
    }

    @Test
    void constantTimeEquals() {
        assertTrue(HmacSigner.equalsConstantTime("abc", "abc"));
        assertFalse(HmacSigner.equalsConstantTime("abc", "abd"));
        assertFalse(HmacSigner.equalsConstantTime(null, "a"));
    }
}
