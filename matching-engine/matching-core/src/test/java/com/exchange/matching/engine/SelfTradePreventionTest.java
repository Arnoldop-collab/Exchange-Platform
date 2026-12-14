package com.exchange.matching.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
        assertEquals(1, engine.matcher("BTCUSDT").snapshotBook().askLevels());
    }
}
