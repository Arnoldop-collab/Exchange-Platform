package com.exchange.core.order.domain;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.order.filter.SymbolRules;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MaxAssetRulesTest {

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
    void rejectsBaseQtyOverLimit() {
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> MaxAssetRules.validate(
                        BTCUSDT,
                        "BUY",
                        new BigDecimal("50000"),
                        new BigDecimal("0.02"),
                        Map.of("BTC", new BigDecimal("0.01"))));
        assertEquals("MAX_ASSET", ex.getCode());
    }

    @Test
    void rejectsQuoteNotionalOverLimit() {
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> MaxAssetRules.validate(
                        BTCUSDT,
                        "BUY",
                        new BigDecimal("50000"),
                        new BigDecimal("0.01"),
                        Map.of("USDT", new BigDecimal("100"))));
        assertEquals("MAX_ASSET", ex.getCode());
    }

    @Test
    void rejectsQuoteOrderQtyOverLimit() {
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> MaxAssetRules.validate(
                        BTCUSDT,
                        "BUY",
                        null,
                        new BigDecimal("0.001"),
                        new BigDecimal("200"),
                        Map.of("USDT", new BigDecimal("100"))));
        assertEquals("MAX_ASSET", ex.getCode());
    }

    @Test
    void allowsWithinLimits() {
        assertDoesNotThrow(
                () -> MaxAssetRules.validate(
                        BTCUSDT,
                        "BUY",
                        new BigDecimal("50000"),
                        new BigDecimal("0.01"),
                        Map.of("BTC", new BigDecimal("0.1"), "USDT", new BigDecimal("1000"))));
    }

    @Test
    void toAssetFilterMapsSorted() {
        List<Map<String, Object>> maps =
                MaxAssetRules.toAssetFilterMaps(Map.of("USDT", new BigDecimal("100"), "BTC", new BigDecimal("0.01")));
        assertEquals(2, maps.size());
        assertEquals("BTC", maps.get(0).get("asset"));
        assertEquals("MAX_ASSET", maps.get(0).get("filterType"));
        assertTrue(maps.get(1).get("limit").toString().contains("100"));
    }
}
