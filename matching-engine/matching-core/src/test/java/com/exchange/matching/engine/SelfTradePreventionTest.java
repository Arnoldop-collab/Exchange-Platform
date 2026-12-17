package com.exchange.matching.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.exchange.matching.persistence.StpMode;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SelfTradePreventionTest {

    @Test
    void expireTakerDoesNotSelfTrade() {
        MatchingEngine engine = new MatchingEngine(null, StpMode.EXPIRE_TAKER, 10);
        UUID account = UUID.randomUUID();
        engine.placeLimit("BTCUSDT", 1L, account, Side.SELL, new BigDecimal("100"), new BigDecimal("1"));
        MatchResult buy = engine.placeLimit(
                "BTCUSDT", 2L, account, Side.BUY, new BigDecimal("100"), new BigDecimal("1"));
        assertTrue(buy.expired());
        assertEquals(0, buy.trades().size());
        assertTrue(buy.expiredMakerOrderIds().isEmpty());
        assertEquals(1, buy.preventedMatches().size());
        assertEquals("EXPIRE_TAKER", buy.preventedMatches().getFirst().selfTradePreventionMode());
        assertEquals(1L, buy.preventedMatches().getFirst().makerOrderId());
        assertEquals(1, engine.matcher("BTCUSDT").snapshotBook().askLevels());
    }

    @Test
    void expireMakerCancelsOwnRestingAndContinues() {
        MatchingEngine engine = new MatchingEngine(null, StpMode.EXPIRE_MAKER, 10);
        UUID account = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        engine.placeLimit("ETHUSDT", 1L, account, Side.SELL, new BigDecimal("10"), new BigDecimal("1"));
        engine.placeLimit("ETHUSDT", 2L, other, Side.SELL, new BigDecimal("11"), new BigDecimal("1"));
        MatchResult buy = engine.placeLimit(
                "ETHUSDT", 3L, account, Side.BUY, new BigDecimal("11"), new BigDecimal("1"));
        assertFalse(buy.expired());
        assertEquals(1, buy.trades().size());
        assertEquals(2L, buy.trades().getFirst().makerOrderId());
        assertEquals(1, buy.expiredMakerOrderIds().size());
        assertEquals(1L, buy.expiredMakerOrderIds().getFirst());
        assertEquals(0, engine.matcher("ETHUSDT").snapshotBook().askLevels());
    }

    @Test
    void expireBothCancelsMakerAndExpiresTaker() {
        MatchingEngine engine = new MatchingEngine(null, StpMode.EXPIRE_BOTH, 10);
        UUID account = UUID.randomUUID();
        engine.placeLimit("BTCUSDT", 10L, account, Side.SELL, new BigDecimal("100"), new BigDecimal("1"));
        MatchResult buy = engine.placeLimit(
                "BTCUSDT", 11L, account, Side.BUY, new BigDecimal("100"), new BigDecimal("1"));
        assertTrue(buy.expired());
        assertEquals(0, buy.trades().size());
        assertEquals(1, buy.expiredMakerOrderIds().size());
        assertEquals(10L, buy.expiredMakerOrderIds().getFirst());
        assertEquals(0, engine.matcher("BTCUSDT").snapshotBook().askLevels());
    }

    @Test
    void decrementReducesBothAndExpiresSmallerTaker() {
        MatchingEngine engine = new MatchingEngine(null, StpMode.NONE, 10);
        UUID account = UUID.randomUUID();
        engine.placeLimit("BTCUSDT", 1L, account, Side.BUY, new BigDecimal("100"), new BigDecimal("6"));
        MatchResult sell = engine.placeLimit(
                "BTCUSDT",
                2L,
                account,
                Side.SELL,
                new BigDecimal("100"),
                new BigDecimal("2"),
                TimeInForce.GTC,
                StpMode.DECREMENT);
        assertTrue(sell.expired());
        assertEquals(0, sell.trades().size());
        assertEquals(1, sell.preventedMatches().size());
        assertEquals("DECREMENT", sell.preventedMatches().getFirst().selfTradePreventionMode());
        assertEquals(0, sell.preventedMatches().getFirst().takerPreventedQuantity().compareTo(new BigDecimal("2")));
        BookOrder maker = engine.matcher("BTCUSDT").snapshotBook().get(1L);
        assertEquals(0, maker.leavesQty().compareTo(new BigDecimal("4")));
        assertTrue(sell.expiredMakerOrderIds().isEmpty());
    }

    @Test
    void decrementExpiresBothWhenEqualQty() {
        MatchingEngine engine = new MatchingEngine(null, StpMode.NONE, 10);
        UUID account = UUID.randomUUID();
        engine.placeLimit("ETHUSDT", 10L, account, Side.SELL, new BigDecimal("10"), new BigDecimal("1"));
        MatchResult buy = engine.placeLimit(
                "ETHUSDT",
                11L,
                account,
                Side.BUY,
                new BigDecimal("10"),
                new BigDecimal("1"),
                TimeInForce.GTC,
                StpMode.DECREMENT);
        assertTrue(buy.expired());
        assertEquals(1, buy.expiredMakerOrderIds().size());
        assertEquals(10L, buy.expiredMakerOrderIds().getFirst());
        assertEquals(0, engine.matcher("ETHUSDT").snapshotBook().askLevels());
    }

    @Test
    void perOrderModeOverridesEngineDefault() {
        // Engine default EXPIRE_TAKER would expire the buy; order-level EXPIRE_MAKER cancels sell instead.
        MatchingEngine engine = new MatchingEngine(null, StpMode.EXPIRE_TAKER, 10);
        UUID account = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        engine.placeLimit("SOLUSDT", 1L, account, Side.SELL, new BigDecimal("10"), new BigDecimal("1"));
        engine.placeLimit("SOLUSDT", 2L, other, Side.SELL, new BigDecimal("11"), new BigDecimal("1"));
        MatchResult buy = engine.placeLimit(
                "SOLUSDT",
                3L,
                account,
                Side.BUY,
                new BigDecimal("11"),
                new BigDecimal("1"),
                TimeInForce.GTC,
                StpMode.EXPIRE_MAKER);
        assertFalse(buy.expired());
        assertEquals(1, buy.trades().size());
        assertEquals(2L, buy.trades().getFirst().makerOrderId());
        assertEquals(1L, buy.expiredMakerOrderIds().getFirst());
    }
}
