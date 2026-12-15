package com.exchange.core.market;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Mirrors frontend depthMath cumulative semantics for LOCAL book levels. */
class DepthCumulativeTest {

    @Test
    void asksAccumulateTowardHigherPrices() {
        List<BigDecimal[]> levels = List.of(
                new BigDecimal[] {new BigDecimal("100"), new BigDecimal("1")},
                new BigDecimal[] {new BigDecimal("101"), new BigDecimal("2")});
        List<BigDecimal> cum = new ArrayList<>();
        BigDecimal c = BigDecimal.ZERO;
        for (BigDecimal[] lvl : levels) {
            c = c.add(lvl[1]);
            cum.add(c);
        }
        assertEquals(0, cum.get(0).compareTo(new BigDecimal("1")));
        assertEquals(0, cum.get(1).compareTo(new BigDecimal("3")));
    }

    @Test
    void bidsAccumulateTowardLowerPrices() {
        List<BigDecimal[]> levels = List.of(
                new BigDecimal[] {new BigDecimal("99"), new BigDecimal("1.5")},
                new BigDecimal[] {new BigDecimal("98"), new BigDecimal("0.5")});
        BigDecimal c = BigDecimal.ZERO;
        for (BigDecimal[] lvl : levels) {
            c = c.add(lvl[1]);
        }
        assertEquals(0, c.compareTo(new BigDecimal("2.0")));
    }
}
