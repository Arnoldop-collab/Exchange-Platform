package com.exchange.core.order.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.order.filter.SymbolRules;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ExchangeInfoCapabilitiesTest {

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
    void symbolPayloadIncludesContingencyFlags() {
        Map<String, Object> s = SymbolCatalog.toExchangeSymbol(BTCUSDT);
        assertEquals(true, s.get("ocoAllowed"));
        assertEquals(true, s.get("otoAllowed"));
        assertEquals(true, s.get("otocoAllowed"));
        assertEquals(true, s.get("opoAllowed"));
        assertEquals(true, s.get("isSpotTradingAllowed"));
        assertEquals(false, s.get("isMarginTradingAllowed"));
        assertEquals(List.of("SPOT"), s.get("permissions"));
        assertEquals("EXPIRE_TAKER", s.get("defaultSelfTradePreventionMode"));
        @SuppressWarnings("unchecked")
        List<String> modes = (List<String>) s.get("allowedSelfTradePreventionModes");
        assertTrue(modes.contains("EXPIRE_BOTH"));
        assertTrue(modes.contains("DECREMENT"));
        @SuppressWarnings("unchecked")
        List<String> types = (List<String>) s.get("orderTypes");
        assertTrue(types.contains("LIMIT_MAKER"));
        assertTrue(types.contains("STOP_LOSS_LIMIT"));
        assertTrue((Boolean) s.get("allowTrailingStop"));
        assertTrue((Boolean) s.get("icebergAllowed"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> filters = (List<Map<String, Object>>) s.get("filters");
        assertTrue(filters.stream().anyMatch(f -> "TRAILING_DELTA".equals(f.get("filterType"))));
        assertTrue(filters.stream().anyMatch(f -> "ICEBERG_PARTS".equals(f.get("filterType"))));
        assertTrue(filters.stream().anyMatch(f -> "MAX_NUM_ICEBERG_ORDERS".equals(f.get("filterType"))));
        assertEquals(true, s.get("cancelReplaceAllowed"));
        assertEquals(true, s.get("amendAllowed"));
        assertEquals(true, s.get("quoteOrderQtyMarketAllowed"));
    }

    @Test
    void buildSorsGroupsByBaseAsset() {
        List<Map<String, Object>> sors = SymbolCatalog.buildSors(List.of(BTCUSDT));
        assertEquals(1, sors.size());
        assertEquals("BTC", sors.get(0).get("baseAsset"));
        assertEquals(List.of("BTCUSDT"), sors.get(0).get("symbols"));
    }

    @Test
    void parseSymbolsJson() {
        Set<String> set = SymbolCatalog.parseSymbolsJson("[\"BTCUSDT\",\"ethusdt\"]");
        assertEquals(Set.of("BTCUSDT", "ETHUSDT"), set);
    }

    @Test
    void parseSymbolsJsonRejectsNonArray() {
        BusinessException ex =
                assertThrows(BusinessException.class, () -> SymbolCatalog.parseSymbolsJson("BTCUSDT"));
        assertEquals("INVALID_SYMBOLS", ex.getCode());
    }
}
