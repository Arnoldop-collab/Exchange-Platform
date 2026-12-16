package com.exchange.core.order.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.order.filter.SymbolRules;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class IcebergRulesTest {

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
    void rejectsTooManyParts() {
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> IcebergRules.validateAndCanonical(
                        BTCUSDT,
                        "LIMIT",
                        "GTC",
                        new BigDecimal("1.0"),
                        new BigDecimal("0.05"))); // 20 parts > 10
        assertEquals("ICEBERG_PARTS", ex.getCode());
    }

    @Test
    void acceptsValidIceberg() {
        BigDecimal v = IcebergRules.validateAndCanonical(
                BTCUSDT, "LIMIT", "GTC", new BigDecimal("0.1"), new BigDecimal("0.01"));
        assertEquals(0, v.compareTo(new BigDecimal("0.01")));
    }

    @Test
    void rejectsNonGtc() {
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> IcebergRules.validateAndCanonical(
                        BTCUSDT, "LIMIT", "IOC", new BigDecimal("0.1"), new BigDecimal("0.01")));
        assertEquals("UNSUPPORTED_TIF", ex.getCode());
    }
}
