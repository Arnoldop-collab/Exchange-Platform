package com.exchange.core.order.filter;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.exchange.core.common.api.BusinessException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class OpenOrderLimitsTest {

    private static final SymbolRules RULES = new SymbolRules(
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
            3,
            1,
            0);

    @Test
    void acceptsUnderCap() {
        assertDoesNotThrow(() -> OpenOrderLimits.assertWithinLimits(RULES, 2, 0, 1, 0));
        assertDoesNotThrow(() -> OpenOrderLimits.assertWithinLimits(RULES, 0, 0, 1, 1));
    }

    @Test
    void rejectsMaxNumOrders() {
        BusinessException ex = assertThrows(
                BusinessException.class, () -> OpenOrderLimits.assertWithinLimits(RULES, 3, 0, 1, 0));
        assertEquals("MAX_NUM_ORDERS", ex.getCode());
    }

    @Test
    void rejectsMaxNumAlgoOrders() {
        BusinessException ex = assertThrows(
                BusinessException.class, () -> OpenOrderLimits.assertWithinLimits(RULES, 1, 1, 1, 1));
        assertEquals("MAX_NUM_ALGO_ORDERS", ex.getCode());
    }

    @Test
    void algoTypeDetection() {
        assertTrue(OpenOrderLimits.isAlgoType("STOP_LOSS"));
        assertTrue(OpenOrderLimits.isAlgoType("TAKE_PROFIT_LIMIT"));
        assertEquals(false, OpenOrderLimits.isAlgoType("LIMIT"));
        assertEquals(false, OpenOrderLimits.isAlgoType("MARKET"));
    }

    @Test
    void rejectsMaxNumIcebergOrders() {
        BusinessException ex = assertThrows(
                BusinessException.class, () -> OpenOrderLimits.assertIcebergWithinLimit(5, 1, 5));
        assertEquals("MAX_NUM_ICEBERG_ORDERS", ex.getCode());
    }

    @Test
    void acceptsIcebergUnderCap() {
        assertDoesNotThrow(() -> OpenOrderLimits.assertIcebergWithinLimit(4, 1, 5));
        assertDoesNotThrow(() -> OpenOrderLimits.assertIcebergWithinLimit(5, 0, 5));
    }
}
