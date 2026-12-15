package com.exchange.matching.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MarketMatchingTest {

    private final MatchingEngine engine = new MatchingEngine();

    @Test
    void marketBuyTakesBestAsksAndDoesNotRest() {
        UUID seller = UUID.randomUUID();
        UUID buyer = UUID.randomUUID();
        engine.placeLimit("BTCUSDT", 1L, seller, Side.SELL, new BigDecimal("100"), new BigDecimal("0.4"));
        engine.placeLimit("BTCUSDT", 2L, seller, Side.SELL, new BigDecimal("101"), new BigDecimal("0.4"));

        MatchResult buy =
                engine.placeMarket("BTCUSDT", 3L, buyer, Side.BUY, new BigDecimal("0.5"));

        assertEquals(2, buy.trades().size());
        assertEquals(0, buy.leavesQty().compareTo(BigDecimal.ZERO));
        assertFalse(buy.resting());
        assertFalse(buy.expired());
        assertEquals(0, engine.matcher("BTCUSDT").snapshotBook().bidLevels());
        assertEquals(1, engine.matcher("BTCUSDT").snapshotBook().askLevels());
    }

    @Test
    void marketPartialExpiresRemainder() {
        UUID seller = UUID.randomUUID();
        UUID buyer = UUID.randomUUID();
        engine.placeLimit("ETHUSDT", 10L, seller, Side.SELL, new BigDecimal("10"), new BigDecimal("0.2"));

        MatchResult buy =
                engine.placeMarket("ETHUSDT", 11L, buyer, Side.BUY, new BigDecimal("1"));

        assertEquals(1, buy.trades().size());
        assertTrue(buy.expired());
        assertFalse(buy.resting());
        assertEquals(0, buy.leavesQty().compareTo(new BigDecimal("0.8")));
        assertEquals(0, engine.matcher("ETHUSDT").snapshotBook().askLevels());
    }
}
