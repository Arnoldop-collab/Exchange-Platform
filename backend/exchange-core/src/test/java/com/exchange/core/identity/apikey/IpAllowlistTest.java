package com.exchange.core.identity.apikey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class IpAllowlistTest {

    @Test
    void emptyAllowlistAllowsAny() {
        assertTrue(IpAllowlist.allows("", "203.0.113.10"));
        assertTrue(IpAllowlist.allows(null, "203.0.113.10"));
    }

    @Test
    void exactMatchAndNormalize() {
        assertTrue(IpAllowlist.allows("127.0.0.1,10.0.0.1", "127.0.0.1"));
        assertFalse(IpAllowlist.allows("127.0.0.1", "203.0.113.9"));
        assertEquals("127.0.0.1,10.0.0.1", IpAllowlist.normalize(" 127.0.0.1 , 10.0.0.1 ,127.0.0.1 "));
    }

    @Test
    void ipv4MappedIpv6() {
        assertTrue(IpAllowlist.allows("127.0.0.1", "::ffff:127.0.0.1"));
    }
}
