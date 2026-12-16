package com.exchange.core.order.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.exchange.core.common.api.BusinessException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class GtdRulesTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-17T00:00:00Z"), ZoneOffset.UTC);

    @Test
    void nonGtdIgnoresNull() {
        assertNull(GtdRules.validateAndCanonical("LIMIT", "GTC", null, CLOCK));
    }

    @Test
    void rejectsGoodTillDateWithoutGtd() {
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> GtdRules.validateAndCanonical("LIMIT", "GTC", CLOCK.millis() + 120_000L, CLOCK));
        assertEquals("PARAM_EXCEPTION", ex.getCode());
    }

    @Test
    void requiresGoodTillDateForGtd() {
        BusinessException ex = assertThrows(
                BusinessException.class, () -> GtdRules.validateAndCanonical("LIMIT", "GTD", null, CLOCK));
        assertEquals("PARAM_EXCEPTION", ex.getCode());
    }

    @Test
    void rejectsTooSoon() {
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> GtdRules.validateAndCanonical("LIMIT", "GTD", CLOCK.millis() + 1_000L, CLOCK));
        assertEquals("PARAM_EXCEPTION", ex.getCode());
    }

    @Test
    void acceptsValidGtd() {
        long gtd = CLOCK.millis() + 120_000L;
        assertEquals(gtd, GtdRules.validateAndCanonical("LIMIT", "GTD", gtd, CLOCK));
    }

    @Test
    void rejectsNonLimit() {
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> GtdRules.validateAndCanonical(
                        "MARKET", "GTD", CLOCK.millis() + 120_000L, CLOCK));
        assertEquals("UNSUPPORTED_TIF", ex.getCode());
    }
}
