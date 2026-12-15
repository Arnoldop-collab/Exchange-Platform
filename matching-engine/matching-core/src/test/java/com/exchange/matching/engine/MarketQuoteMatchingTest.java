package com.exchange.matching.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MarketQuoteMatchingTest {

    private final MatchingEngine engine = new MatchingEngine();

    @Test
    void buyByQuoteSpendsAcrossAsks() {
        UUID seller = UUID.randomUUID();
        UUID buyer = UUID.randomUUID();
        engine.placeLimit("BTCUSDT", 1L, seller, Side.SELL, new BigDecimal("100"), new BigDecimal("1"));
        engine.placeLimit("BTCUSDT", 2L, seller, Side.SELL, new BigDecimal("110"), new BigDecimal("1"));

        // 100 quote buys 1.0 @ 100; remaining quote not enough for another full unit at 110 with DOWN rounding
        MatchResult buy = engine.placeMarketByQuote(
                "BTCUSDT", 3L, buyer, Side.BUY, new BigDecimal("150"));

        assertEquals(2, buy.trades().size());
        assertEquals(0, buy.trades().get(0).qty().compareTo(new BigDecimal("1")));
        // 50 quote left at 110 → floor 50/110 = 0.4545... 
        assertTrue(buy.trades().get(1).qty().signum() > 0);
        assertFalse(buy.resting());
    }

    @Test
    void buyByQuoteExpiresWhenBookEmpty() {
        UUID buyer = UUID.randomUUID();
        MatchResult buy = engine.placeMarketByQuote(
                "ETHUSDT", 10L, buyer, Side.BUY, new BigDecimal("100"));
        assertTrue(buy.expired());
        assertEquals(0, buy.trades().size());
        assertEquals(0, buy.leavesQty().compareTo(new BigDecimal("100")));
    }

    @Test
    void sellByQuoteReceivesAcrossBids() {
        UUID buyer = UUID.randomUUID();
        UUID seller = UUID.randomUUID();
        engine.placeLimit("BTCUSDT", 20L, buyer, Side.BUY, new BigDecimal("100"), new BigDecimal("1"));
        engine.placeLimit("BTCUSDT", 21L, buyer, Side.BUY, new BigDecimal("90"), new BigDecimal("1"));

        // Target 150 quote: 1.0 @ 100 (=100) + floor(50/90) @ 90
        MatchResult sell = engine.placeMarketByQuote(
                "BTCUSDT", 22L, seller, Side.SELL, new BigDecimal("150"));

        assertEquals(2, sell.trades().size());
        assertEquals(0, sell.trades().get(0).qty().compareTo(new BigDecimal("1")));
        assertTrue(sell.trades().get(1).qty().signum() > 0);
        assertFalse(sell.resting());
        BigDecimal received = sell.trades().stream()
                .map(t -> t.price().multiply(t.qty()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertTrue(received.compareTo(new BigDecimal("150")) <= 0);
    }

    @Test
    void sellByQuoteExpiresWhenBookEmpty() {
        UUID seller = UUID.randomUUID();
        MatchResult sell = engine.placeMarketByQuote(
                "ETHUSDT", 30L, seller, Side.SELL, new BigDecimal("100"));
        assertTrue(sell.expired());
        assertEquals(0, sell.trades().size());
        assertEquals(0, sell.leavesQty().compareTo(new BigDecimal("100")));
    }
}
