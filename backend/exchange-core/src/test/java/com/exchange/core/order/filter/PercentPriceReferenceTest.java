package com.exchange.core.order.filter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class PercentPriceReferenceTest {

    private static final SymbolRules WITH_VWAP = rules(5);
    private static final SymbolRules NO_VWAP = rules(0);

    @Test
    void prefersVwapWhenConfigured() {
        assertEquals(
                new BigDecimal("49500"),
                PercentPriceReference.resolve(
                        WITH_VWAP, new BigDecimal("49500"), new BigDecimal("48000")));
    }

    @Test
    void fallsBackWhenVwapMissing() {
        assertEquals(
                new BigDecimal("48000"),
                PercentPriceReference.resolve(WITH_VWAP, null, new BigDecimal("48000")));
    }

    @Test
    void ignoresVwapWhenMinsZero() {
        assertEquals(
                new BigDecimal("48000"),
                PercentPriceReference.resolve(
                        NO_VWAP, new BigDecimal("49500"), new BigDecimal("48000")));
    }

    @Test
    void nullWhenNoRef() {
        assertNull(PercentPriceReference.resolve(WITH_VWAP, null, null));
    }

    private static SymbolRules rules(int avgMins) {
        return new SymbolRules(
                "BTCUSDT",
                "BTC",
                "USDT",
                2,
                6,
                new BigDecimal("0.01"),
                new BigDecimal("0.000001"),
                new BigDecimal("0.00001"),
                new BigDecimal("5"),
                "TRADING",
                10,
                10,
                new BigDecimal("5"),
                new BigDecimal("0.2"),
                200,
                5,
                avgMins);
    }
}
