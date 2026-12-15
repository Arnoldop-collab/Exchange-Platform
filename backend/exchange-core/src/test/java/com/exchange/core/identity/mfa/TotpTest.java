package com.exchange.core.identity.mfa;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class TotpTest {

    @Test
    void rfc6238Sha1SixDigitsAtT59() {
        // RFC 6238 Appendix B: key = ASCII "12345678901234567890", T=59 → 8-digit 94287082 → 6-digit 287082
        String secret = Totp.encodeBase32("12345678901234567890".getBytes(StandardCharsets.US_ASCII));
        long counter = 59L / 30L;
        assertEquals("287082", Totp.generateCode(secret, counter));
        assertTrue(Totp.verify(secret, "287082", 59_000L));
        assertFalse(Totp.verify(secret, "000000", 59_000L));
    }

    @Test
    void generatedSecretRoundTrip() {
        String secret = Totp.generateSecret();
        long now = System.currentTimeMillis();
        long counter = (now / 1000L) / 30L;
        String code = Totp.generateCode(secret, counter);
        assertTrue(Totp.verify(secret, code, now));
    }
}
