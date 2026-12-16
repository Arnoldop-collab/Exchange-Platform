package com.exchange.matching.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class IcebergMatchingTest {

    @Test
    void depthShowsOnlyVisibleSlice() {
        MatchingEngine engine = new MatchingEngine();
        UUID seller = UUID.randomUUID();
        engine.placeLimit(
                "BTCUSDT",
                1L,
                seller,
                Side.SELL,
                new BigDecimal("100"),
                new BigDecimal("1.0"),
                TimeInForce.GTC,
                null,
                new BigDecimal("0.2"));

        List<List<BigDecimal>> asks = engine.matcher("BTCUSDT").snapshotBook().askDepth(5);
        assertEquals(1, asks.size());
        assertEquals(0, asks.getFirst().get(1).compareTo(new BigDecimal("0.2")));
    }

    @Test
    void visibleRefreshAfterSliceFill() {
        MatchingEngine engine = new MatchingEngine();
        UUID seller = UUID.randomUUID();
        UUID buyer = UUID.randomUUID();
        engine.placeLimit(
                "BTCUSDT",
                10L,
                seller,
                Side.SELL,
                new BigDecimal("100"),
                new BigDecimal("0.5"),
                TimeInForce.GTC,
                null,
                new BigDecimal("0.2"));

        MatchResult buy = engine.placeLimit(
                "BTCUSDT", 11L, buyer, Side.BUY, new BigDecimal("100"), new BigDecimal("0.2"));
        assertEquals(1, buy.trades().size());
        assertEquals(0, buy.leavesQty().compareTo(BigDecimal.ZERO));

        List<List<BigDecimal>> asks = engine.matcher("BTCUSDT").snapshotBook().askDepth(5);
        assertEquals(1, asks.size());
        // Next visible slice after refresh.
        assertEquals(0, asks.getFirst().get(1).compareTo(new BigDecimal("0.2")));

        MatchResult cancel = engine.cancel("BTCUSDT", 10L);
        assertTrue(cancel.canceled());
        assertEquals(0, cancel.leavesQty().compareTo(new BigDecimal("0.3")));
    }
}
