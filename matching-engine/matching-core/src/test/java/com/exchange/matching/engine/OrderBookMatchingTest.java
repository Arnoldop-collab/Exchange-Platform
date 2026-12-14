package com.exchange.matching.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderBookMatchingTest {

    private final MatchingEngine engine = new MatchingEngine();

    @Test
    void priceTimePriorityFullFill() {
        UUID seller = UUID.randomUUID();
        UUID buyer = UUID.randomUUID();
        MatchResult sell = engine.placeLimit(
                "BTCUSDT", 1L, seller, Side.SELL, new BigDecimal("100"), new BigDecimal("1"));
        assertTrue(sell.resting());
        assertEquals(0, sell.trades().size());

        MatchResult buy = engine.placeLimit(
                "BTCUSDT", 2L, buyer, Side.BUY, new BigDecimal("100"), new BigDecimal("1"));
        assertFalse(buy.resting());
        assertEquals(1, buy.trades().size());
        assertEquals(0, buy.leavesQty().compareTo(BigDecimal.ZERO));
        assertEquals(new BigDecimal("100"), buy.trades().getFirst().price());
        assertEquals(1L, buy.trades().getFirst().makerOrderId());
        assertEquals(2L, buy.trades().getFirst().takerOrderId());
    }

    @Test
    void partialFillRestingRemainder() {
        UUID seller = UUID.randomUUID();
        UUID buyer = UUID.randomUUID();
        engine.placeLimit("BTCUSDT", 10L, seller, Side.SELL, new BigDecimal("50"), new BigDecimal("2"));
        MatchResult buy = engine.placeLimit(
                "BTCUSDT", 11L, buyer, Side.BUY, new BigDecimal("50"), new BigDecimal("0.5"));
        assertEquals(1, buy.trades().size());
        assertEquals(0, buy.leavesQty().compareTo(BigDecimal.ZERO));
        MatchResult cancel = engine.cancel("BTCUSDT", 10L);
        assertEquals(0, cancel.leavesQty().compareTo(new BigDecimal("1.5")));
    }

    @Test
    void cancelRemovesFromBook() {
        UUID seller = UUID.randomUUID();
        engine.placeLimit("ETHUSDT", 100L, seller, Side.SELL, new BigDecimal("10"), new BigDecimal("3"));
        MatchResult cancel = engine.cancel("ETHUSDT", 100L);
        assertTrue(cancel.canceled());
        MatchResult buy = engine.placeLimit(
                "ETHUSDT", 101L, UUID.randomUUID(), Side.BUY, new BigDecimal("10"), new BigDecimal("1"));
        assertTrue(buy.resting());
        assertEquals(0, buy.trades().size());
    }
}
