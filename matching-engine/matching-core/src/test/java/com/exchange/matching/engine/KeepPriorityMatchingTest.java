package com.exchange.matching.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.exchange.matching.persistence.StpMode;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class KeepPriorityMatchingTest {

    private final MatchingEngine engine = new MatchingEngine();

    @Test
    void samePriceReduceKeepsSeqAndQueuePosition() {
        UUID sellerA = UUID.randomUUID();
        UUID sellerB = UUID.randomUUID();
        UUID buyer = UUID.randomUUID();

        engine.placeLimit("BTCUSDT", 1L, sellerA, Side.SELL, new BigDecimal("100"), new BigDecimal("2"));
        engine.placeLimit("BTCUSDT", 2L, sellerB, Side.SELL, new BigDecimal("100"), new BigDecimal("2"));

        BookOrder first = engine.matcher("BTCUSDT").snapshotBook().get(1L);
        long seqBefore = first.seq();

        MatchResult reduced = engine.amendReduceKeepPriority("BTCUSDT", 1L, new BigDecimal("1"));
        assertTrue(reduced.resting());
        assertFalse(reduced.canceled());
        assertEquals(0, reduced.leavesQty().compareTo(new BigDecimal("1")));

        BookOrder after = engine.matcher("BTCUSDT").snapshotBook().get(1L);
        assertEquals(seqBefore, after.seq());
        assertEquals(0, after.leavesQty().compareTo(new BigDecimal("1")));

        // First resting at price still order 1 — keep-priority vs cancel+replace would lose to order 2.
        MatchResult buy = engine.placeLimit(
                "BTCUSDT", 3L, buyer, Side.BUY, new BigDecimal("100"), new BigDecimal("1"));
        assertEquals(1, buy.trades().size());
        assertEquals(1L, buy.trades().getFirst().makerOrderId());
        assertEquals(0, buy.trades().getFirst().qty().compareTo(new BigDecimal("1")));
    }

    @Test
    void missingOrderReturnsCanceledNotResting() {
        MatchResult missing = engine.amendReduceKeepPriority("ETHUSDT", 99L, new BigDecimal("1"));
        assertTrue(missing.canceled());
        assertFalse(missing.resting());
    }

    @Test
    void journalReplayPreservesReducedLeaves(@TempDir Path tempDir) {
        UUID seller = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
        MatchingEngine first = new MatchingEngine(tempDir, StpMode.NONE, 100);
        first.placeLimit("BTCUSDT", 10L, seller, Side.SELL, new BigDecimal("50"), new BigDecimal("3"));
        MatchResult reduced = first.amendReduceKeepPriority("BTCUSDT", 10L, new BigDecimal("1.5"));
        assertTrue(reduced.resting());
        long seq = first.matcher("BTCUSDT").snapshotBook().get(10L).seq();

        MatchingEngine second = new MatchingEngine(tempDir, StpMode.NONE, 100);
        BookOrder restored = second.matcher("BTCUSDT").snapshotBook().get(10L);
        assertEquals(0, restored.leavesQty().compareTo(new BigDecimal("1.5")));
        assertEquals(seq, restored.seq());
        assertEquals(2L, second.matcher("BTCUSDT").commandSeq());
    }

    @Test
    void opposingMatchOrderUnchangedAfterReduce() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        engine.placeLimit("SOLUSDT", 20L, a, Side.SELL, new BigDecimal("10"), new BigDecimal("5"));
        engine.placeLimit("SOLUSDT", 21L, b, Side.SELL, new BigDecimal("10"), new BigDecimal("5"));
        engine.amendReduceKeepPriority("SOLUSDT", 20L, new BigDecimal("2"));

        List<BookOrder> makers = engine.matcher("SOLUSDT").snapshotBook().opposingOrdersInMatchOrder(Side.BUY);
        assertEquals(2, makers.size());
        assertEquals(20L, makers.get(0).orderId());
        assertEquals(21L, makers.get(1).orderId());
    }
}
