package com.exchange.core.order.filter;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.exchange.core.common.api.BusinessException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class PreTradeFiltersTest {

    private static final SymbolRules BTCUSDT = new SymbolRules(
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
            0);

    @Test
    void acceptsValidLimit() {
        assertDoesNotThrow(() -> PreTradeFilters.validateLimit(
                BTCUSDT, new BigDecimal("50000.00"), new BigDecimal("0.010000")));
        BigDecimal price = PreTradeFilters.canonicalPrice(BTCUSDT, new BigDecimal("50000"));
        BigDecimal qty = PreTradeFilters.canonicalQty(BTCUSDT, new BigDecimal("0.01"));
        assertEquals(new BigDecimal("50000.00"), price);
        assertEquals(new BigDecimal("0.010000"), qty);
    }

    @Test
    void rejectsIllegalPriceTick() {
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> PreTradeFilters.validateLimit(
                        BTCUSDT, new BigDecimal("50000.001"), new BigDecimal("0.01")));
        assertEquals("PRICE_FILTER", ex.getCode());
    }

    @Test
    void rejectsPriceBelowMinTick() {
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> PreTradeFilters.validateLimit(
                        BTCUSDT, new BigDecimal("0.001"), new BigDecimal("1")));
        assertEquals("PRICE_FILTER", ex.getCode());
    }

    @Test
    void rejectsIllegalQtyStep() {
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> PreTradeFilters.validateLimit(
                        BTCUSDT, new BigDecimal("50000"), new BigDecimal("0.0000005")));
        assertEquals("LOT_SIZE", ex.getCode());
    }

    @Test
    void rejectsBelowMinQty() {
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> PreTradeFilters.validateLimit(
                        BTCUSDT, new BigDecimal("50000"), new BigDecimal("0.000001")));
        assertEquals("LOT_SIZE", ex.getCode());
        assertTrue(ex.getMessage().contains("minQty"));
    }

    @Test
    void rejectsBelowMinNotional() {
        // 0.01 * 0.01 = 0.0001 << 5
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> PreTradeFilters.validateLimit(
                        BTCUSDT, new BigDecimal("0.01"), new BigDecimal("0.01")));
        assertEquals("MIN_NOTIONAL", ex.getCode());
    }

    @Test
    void doesNotSilentlyRoundOffTickToPass() {
        // Former HALF_UP normalize would turn 100.004 → 100.00 and incorrectly pass.
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> PreTradeFilters.validateLimit(
                        BTCUSDT, new BigDecimal("100.004"), new BigDecimal("0.1")));
        assertEquals("PRICE_FILTER", ex.getCode());
    }

    @Test
    void isMultipleOfHandlesScaleDifferences() {
        assertTrue(PreTradeFilters.isMultipleOf(new BigDecimal("0.010000"), new BigDecimal("0.000001")));
        assertTrue(PreTradeFilters.isMultipleOf(new BigDecimal("50000"), new BigDecimal("0.01")));
    }

    @Test
    void rejectsPercentPriceAboveBand() {
        // ref=10000 → max=50000; price 50000.01 would fail PRICE tick first — use 60000
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> PreTradeFilters.validateLimit(
                        BTCUSDT,
                        new BigDecimal("60000"),
                        new BigDecimal("0.01"),
                        new BigDecimal("10000")));
        assertEquals("PERCENT_PRICE", ex.getCode());
    }

    @Test
    void rejectsPercentPriceBelowBand() {
        // ref=10000 → min=2000
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> PreTradeFilters.validateLimit(
                        BTCUSDT,
                        new BigDecimal("1000"),
                        new BigDecimal("0.01"),
                        new BigDecimal("10000")));
        assertEquals("PERCENT_PRICE", ex.getCode());
    }

    @Test
    void acceptsPercentPriceInsideBand() {
        assertDoesNotThrow(() -> PreTradeFilters.validateLimit(
                BTCUSDT,
                new BigDecimal("30000"),
                new BigDecimal("0.01"),
                new BigDecimal("10000")));
    }

    @Test
    void skipsPercentPriceWhenNoReference() {
        assertDoesNotThrow(() -> PreTradeFilters.validateLimit(
                BTCUSDT, new BigDecimal("50000"), new BigDecimal("0.01"), null));
    }
}
