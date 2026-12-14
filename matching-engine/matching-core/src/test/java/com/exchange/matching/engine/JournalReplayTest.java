package com.exchange.matching.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.exchange.matching.persistence.StpMode;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JournalReplayTest {

    @TempDir
    Path tempDir;

    @Test
    void crashRecoveryRestoresRestingBookAndTradeSeq() {
        UUID seller = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID buyer = UUID.fromString("00000000-0000-0000-0000-000000000002");

        MatchingEngine engine1 = new MatchingEngine(tempDir, StpMode.NONE, 2);
        engine1.placeLimit("BTCUSDT", 1L, seller, Side.SELL, new BigDecimal("100"), new BigDecimal("1"));
        MatchResult buy = engine1.placeLimit(
                "BTCUSDT", 2L, buyer, Side.BUY, new BigDecimal("100"), new BigDecimal("0.4"));
        assertEquals(1, buy.trades().size());
        assertTrue(buy.trades().getFirst().tradeId().endsWith("-1"));
        engine1.placeLimit("BTCUSDT", 3L, seller, Side.SELL, new BigDecimal("101"), new BigDecimal("2"));

        assertEquals(1L, engine1.matcher("BTCUSDT").tradeSeq());
        assertEquals(3L, engine1.matcher("BTCUSDT").commandSeq());
        assertEquals(2, engine1.matcher("BTCUSDT").snapshotBook().askLevels());

        MatchingEngine engine2 = new MatchingEngine(tempDir, StpMode.NONE, 2);
        assertEquals(1L, engine2.matcher("BTCUSDT").tradeSeq());
        assertEquals(3L, engine2.matcher("BTCUSDT").commandSeq());
        assertEquals(2, engine2.matcher("BTCUSDT").snapshotBook().askLevels());

        // Consume remaining 0.6 of order 1 at 100.
        MatchResult buy2 = engine2.placeLimit(
                "BTCUSDT", 4L, buyer, Side.BUY, new BigDecimal("100"), new BigDecimal("0.6"));
        assertEquals(1, buy2.trades().size());
        assertTrue(buy2.trades().getFirst().tradeId().endsWith("-2"));
        assertEquals(1L, buy2.trades().getFirst().makerOrderId());
        assertEquals(1, engine2.matcher("BTCUSDT").snapshotBook().askLevels());
    }

    @Test
    void deterministicReplaySameTradeIds() {
        Path dir = tempDir.resolve("det");
        UUID a = UUID.fromString("00000000-0000-0000-0000-00000000000a");
        UUID b = UUID.fromString("00000000-0000-0000-0000-00000000000b");

        MatchingEngine first = new MatchingEngine(dir, StpMode.NONE, 100);
        first.placeLimit("ETHUSDT", 10L, a, Side.SELL, new BigDecimal("10"), new BigDecimal("5"));
        MatchResult fill = first.placeLimit("ETHUSDT", 11L, b, Side.BUY, new BigDecimal("10"), new BigDecimal("5"));
        String tradeId1 = fill.trades().getFirst().tradeId();
        assertTrue(tradeId1.endsWith("-1"));
        assertEquals(first.engineEpoch(), tradeId1.split("-")[1]);

        MatchingEngine second = new MatchingEngine(dir, StpMode.NONE, 100);
        assertEquals(first.engineEpoch(), second.engineEpoch());
        MatchResult sell = second.placeLimit("ETHUSDT", 12L, a, Side.SELL, new BigDecimal("11"), new BigDecimal("1"));
        assertTrue(sell.resting());
        MatchResult buy = second.placeLimit("ETHUSDT", 13L, b, Side.BUY, new BigDecimal("11"), new BigDecimal("1"));
        assertFalse(buy.resting());
        assertTrue(buy.trades().getFirst().tradeId().endsWith("-2"));
        assertTrue(buy.trades().getFirst().tradeId().contains(second.engineEpoch()));
    }
}
