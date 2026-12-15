package com.exchange.matching.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TimeInForceMatchingTest {

    private final MatchingEngine engine = new MatchingEngine();

    @Test
    void iocPartialFillExpiresRemainderAndDoesNotRest() {
        UUID seller = UUID.randomUUID();
        UUID buyer = UUID.randomUUID();
        engine.placeLimit("BTCUSDT", 1L, seller, Side.SELL, new BigDecimal("100"), new BigDecimal("0.4"));

        MatchResult buy = engine.placeLimit(
                "BTCUSDT",
                2L,
                buyer,
                Side.BUY,
                new BigDecimal("100"),
                new BigDecimal("1"),
                TimeInForce.IOC);

        assertEquals(1, buy.trades().size());
        assertTrue(buy.expired());
        assertFalse(buy.resting());
        assertEquals(0, buy.leavesQty().compareTo(new BigDecimal("0.6")));
        assertEquals(0, engine.matcher("BTCUSDT").snapshotBook().bidLevels());
        assertEquals(0, engine.matcher("BTCUSDT").snapshotBook().askLevels());
    }

    @Test
    void iocNoLiquidityExpiresFully() {
        UUID buyer = UUID.randomUUID();
        MatchResult buy = engine.placeLimit(
                "ETHUSDT",
                10L,
                buyer,
                Side.BUY,
                new BigDecimal("10"),
                new BigDecimal("1"),
                TimeInForce.IOC);
        assertTrue(buy.expired());
        assertEquals(0, buy.trades().size());
        assertEquals(0, buy.leavesQty().compareTo(new BigDecimal("1")));
        assertEquals(0, engine.matcher("ETHUSDT").snapshotBook().bidLevels());
    }

    @Test
    void fokRejectsWhenInsufficientLiquidity() {
        UUID seller = UUID.randomUUID();
        UUID buyer = UUID.randomUUID();
        engine.placeLimit("BTCUSDT", 20L, seller, Side.SELL, new BigDecimal("50"), new BigDecimal("0.3"));

        MatchResult buy = engine.placeLimit(
                "BTCUSDT",
                21L,
                buyer,
                Side.BUY,
                new BigDecimal("50"),
                new BigDecimal("1"),
                TimeInForce.FOK);

        assertTrue(buy.expired());
        assertEquals(0, buy.trades().size());
        assertEquals(1, engine.matcher("BTCUSDT").snapshotBook().askLevels());
    }

    @Test
    void fokFullyFillsWhenLiquidityEnough() {
        UUID seller = UUID.randomUUID();
        UUID buyer = UUID.randomUUID();
        engine.placeLimit("BTCUSDT", 30L, seller, Side.SELL, new BigDecimal("50"), new BigDecimal("2"));

        MatchResult buy = engine.placeLimit(
                "BTCUSDT",
                31L,
                buyer,
                Side.BUY,
                new BigDecimal("50"),
                new BigDecimal("1"),
                TimeInForce.FOK);

        assertFalse(buy.expired());
        assertFalse(buy.resting());
        assertEquals(1, buy.trades().size());
        assertEquals(0, buy.leavesQty().compareTo(BigDecimal.ZERO));
    }

    @Test
    void gtxExpiresWhenWouldTake() {
        UUID seller = UUID.randomUUID();
        UUID buyer = UUID.randomUUID();
        engine.placeLimit("BTCUSDT", 40L, seller, Side.SELL, new BigDecimal("100"), new BigDecimal("1"));

        MatchResult buy = engine.placeLimit(
                "BTCUSDT",
                41L,
                buyer,
                Side.BUY,
                new BigDecimal("100"),
                new BigDecimal("0.5"),
                TimeInForce.GTX);

        assertTrue(buy.expired());
        assertFalse(buy.resting());
        assertEquals(0, buy.trades().size());
        assertEquals(1, engine.matcher("BTCUSDT").snapshotBook().askLevels());
        assertEquals(0, engine.matcher("BTCUSDT").snapshotBook().bidLevels());
    }

    @Test
    void gtxRestsWhenWouldNotTake() {
        UUID seller = UUID.randomUUID();
        UUID buyer = UUID.randomUUID();
        engine.placeLimit("BTCUSDT", 50L, seller, Side.SELL, new BigDecimal("101"), new BigDecimal("1"));

        MatchResult buy = engine.placeLimit(
                "BTCUSDT",
                51L,
                buyer,
                Side.BUY,
                new BigDecimal("100"),
                new BigDecimal("0.5"),
                TimeInForce.GTX);

        assertFalse(buy.expired());
        assertTrue(buy.resting());
        assertEquals(0, buy.trades().size());
        assertEquals(1, engine.matcher("BTCUSDT").snapshotBook().bidLevels());
    }
}
