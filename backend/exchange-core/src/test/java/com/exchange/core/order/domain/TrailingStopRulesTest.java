package com.exchange.core.order.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.exchange.core.common.api.BusinessException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class TrailingStopRulesTest {

    @Test
    void sellTracksMaxAndTriggersOnDrop() {
        BigDecimal extreme = new BigDecimal("100");
        extreme = TrailingStopRules.updateExtreme("SELL", extreme, new BigDecimal("105"));
        assertEquals(0, extreme.compareTo(new BigDecimal("105")));
        // 100 BIPs = 1%: trigger at <= 105 * 0.99 = 103.95
        assertFalse(TrailingStopRules.shouldTrailTrigger("SELL", extreme, new BigDecimal("104"), 100));
        assertTrue(TrailingStopRules.shouldTrailTrigger("SELL", extreme, new BigDecimal("103.95"), 100));
        assertTrue(TrailingStopRules.shouldTrailTrigger("SELL", extreme, new BigDecimal("100"), 100));
    }

    @Test
    void buyTracksMinAndTriggersOnRise() {
        BigDecimal extreme = new BigDecimal("100");
        extreme = TrailingStopRules.updateExtreme("BUY", extreme, new BigDecimal("95"));
        assertEquals(0, extreme.compareTo(new BigDecimal("95")));
        // 200 BIPs = 2%: trigger at >= 95 * 1.02 = 96.9
        assertFalse(TrailingStopRules.shouldTrailTrigger("BUY", extreme, new BigDecimal("96"), 200));
        assertTrue(TrailingStopRules.shouldTrailTrigger("BUY", extreme, new BigDecimal("96.9"), 200));
    }

    @Test
    void filterBandMatchesBinanceAboveBelow() {
        assertTrue(TrailingStopRules.usesAboveDeltaBand("STOP_LOSS", "BUY"));
        assertTrue(TrailingStopRules.usesAboveDeltaBand("TAKE_PROFIT_LIMIT", "SELL"));
        assertFalse(TrailingStopRules.usesAboveDeltaBand("STOP_LOSS_LIMIT", "SELL"));
        assertFalse(TrailingStopRules.usesAboveDeltaBand("TAKE_PROFIT", "BUY"));
    }

    @Test
    void validateRejectsOutOfRange() {
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> TrailingStopRules.validateTrailingDelta("STOP_LOSS", "SELL", 5L));
        assertEquals("TRAILING_DELTA", ex.getCode());
    }

    @Test
    void validateAcceptsInBand() {
        TrailingStopRules.validateTrailingDelta("STOP_LOSS", "SELL", 100L);
        TrailingStopRules.validateTrailingDelta("STOP_LOSS", "BUY", 100L);
    }
}
