package com.exchange.core.market;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BookTickerTest {

    @Test
    void extractsBestBidAsk() {
        Map<String, Object> book = Map.of(
                "lastUpdateId", 42L,
                "bids", List.of(List.of("50000.00", "1.5"), List.of("49999.00", "2")),
                "asks", List.of(List.of("50001.00", "0.8"), List.of("50002.00", "3")));
        Map<String, Object> t = BookTicker.fromBook("btcusdt", book);
        assertEquals("BTCUSDT", t.get("symbol"));
        assertEquals("50000.00", t.get("bidPrice"));
        assertEquals("1.5", t.get("bidQty"));
        assertEquals("50001.00", t.get("askPrice"));
        assertEquals("0.8", t.get("askQty"));
        assertEquals(42L, t.get("lastUpdateId"));
    }

    @Test
    void emptyBookYieldsNulls() {
        Map<String, Object> t = BookTicker.fromBook("ETHUSDT", Map.of("bids", List.of(), "asks", List.of()));
        assertNull(t.get("bidPrice"));
        assertNull(t.get("askPrice"));
    }

    @Test
    void wsEventUsesBinanceFieldNames() {
        Map<String, Object> rest = BookTicker.fromBook(
                "BTCUSDT",
                Map.of(
                        "lastUpdateId",
                        7L,
                        "bids",
                        List.of(List.of("1", "2")),
                        "asks",
                        List.of(List.of("3", "4"))));
        Map<String, Object> evt = BookTicker.toWsEvent(rest);
        assertEquals("bookTicker", evt.get("e"));
        assertEquals(7L, evt.get("u"));
        assertEquals("BTCUSDT", evt.get("s"));
        assertEquals("1", evt.get("b"));
        assertEquals("2", evt.get("B"));
        assertEquals("3", evt.get("a"));
        assertEquals("4", evt.get("A"));
    }
}
