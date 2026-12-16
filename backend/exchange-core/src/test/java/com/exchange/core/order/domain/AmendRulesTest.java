package com.exchange.core.order.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.order.filter.SymbolRules;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class AmendRulesTest {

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
    void acceptsPriceAmend() {
        AmendRules.AmendPlan plan = AmendRules.plan(
                BTCUSDT,
                "LIMIT",
                "GTC",
                "NEW",
                new BigDecimal("50000.00"),
                new BigDecimal("0.010000"),
                BigDecimal.ZERO,
                null,
                null,
                new BigDecimal("49900.00"),
                null,
                new BigDecimal("50000"));
        assertEquals(0, plan.newPrice().compareTo(new BigDecimal("49900.00")));
        assertTrue(plan.priceChanged());
        assertFalse(plan.keepPriority());
    }

    @Test
    void samePriceQtyDecreaseIsKeepPriority() {
        AmendRules.AmendPlan plan = AmendRules.plan(
                BTCUSDT,
                "LIMIT",
                "GTC",
                "NEW",
                new BigDecimal("50000.00"),
                new BigDecimal("0.010000"),
                BigDecimal.ZERO,
                null,
                null,
                null,
                new BigDecimal("0.004000"),
                new BigDecimal("50000"));
        assertTrue(plan.keepPriority());
        assertFalse(plan.priceChanged());
        assertTrue(plan.qtyChanged());
        assertEquals(0, plan.leavesQty().compareTo(new BigDecimal("0.004000")));
    }

    @Test
    void samePriceQtyIncreaseIsNotKeepPriority() {
        AmendRules.AmendPlan plan = AmendRules.plan(
                BTCUSDT,
                "LIMIT",
                "GTC",
                "NEW",
                new BigDecimal("50000.00"),
                new BigDecimal("0.010000"),
                BigDecimal.ZERO,
                null,
                null,
                null,
                new BigDecimal("0.020000"),
                new BigDecimal("50000"));
        assertFalse(plan.keepPriority());
        assertTrue(plan.qtyChanged());
    }

    @Test
    void planKeepPriorityAcceptsDecrease() {
        AmendRules.AmendPlan plan = AmendRules.planKeepPriority(
                BTCUSDT,
                "LIMIT",
                "GTC",
                "NEW",
                new BigDecimal("50000.00"),
                new BigDecimal("0.010000"),
                BigDecimal.ZERO,
                null,
                null,
                new BigDecimal("0.004000"),
                new BigDecimal("50000"));
        assertTrue(plan.keepPriority());
        assertEquals(0, plan.newOrigQty().compareTo(new BigDecimal("0.004000")));
    }

    @Test
    void planKeepPriorityRejectsIncrease() {
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> AmendRules.planKeepPriority(
                        BTCUSDT,
                        "LIMIT",
                        "GTC",
                        "NEW",
                        new BigDecimal("50000.00"),
                        new BigDecimal("0.010000"),
                        BigDecimal.ZERO,
                        null,
                        null,
                        new BigDecimal("0.020000"),
                        new BigDecimal("50000")));
        assertEquals("PARAM_EXCEPTION", ex.getCode());
    }

    @Test
    void rejectsBelowExecuted() {
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> AmendRules.plan(
                        BTCUSDT,
                        "LIMIT",
                        "GTC",
                        "PARTIALLY_FILLED",
                        new BigDecimal("50000.00"),
                        new BigDecimal("0.010000"),
                        new BigDecimal("0.006000"),
                        null,
                        null,
                        null,
                        new BigDecimal("0.005000"),
                        new BigDecimal("50000")));
        assertEquals("PARAM_EXCEPTION", ex.getCode());
    }

    @Test
    void rejectsIceberg() {
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> AmendRules.plan(
                        BTCUSDT,
                        "LIMIT",
                        "GTC",
                        "NEW",
                        new BigDecimal("50000.00"),
                        new BigDecimal("0.100000"),
                        BigDecimal.ZERO,
                        new BigDecimal("0.010000"),
                        null,
                        new BigDecimal("49900.00"),
                        null,
                        new BigDecimal("50000")));
        assertEquals("AMEND_NOT_ALLOWED", ex.getCode());
    }

    @Test
    void rejectsNoChangeFields() {
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> AmendRules.plan(
                        BTCUSDT,
                        "LIMIT",
                        "GTC",
                        "NEW",
                        new BigDecimal("50000.00"),
                        new BigDecimal("0.010000"),
                        BigDecimal.ZERO,
                        null,
                        null,
                        null,
                        null,
                        new BigDecimal("50000")));
        assertEquals("PARAM_EXCEPTION", ex.getCode());
    }
}
