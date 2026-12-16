package com.exchange.core.market;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TradingDayTickerTest {

    @Test
    void parsesTimeZoneHoursAndMinutes() {
        assertEquals(ZoneOffset.ofHours(0), TradingDayTicker.parseTimeZone("0"));
        assertEquals(ZoneOffset.ofHours(8), TradingDayTicker.parseTimeZone("8"));
        assertEquals(ZoneOffset.ofHoursMinutes(-1, 0), TradingDayTicker.parseTimeZone("-1:00"));
        assertEquals(ZoneOffset.ofHoursMinutes(5, 45), TradingDayTicker.parseTimeZone("05:45"));
    }

    @Test
    void rejectsBadTimeZone() {
        assertThrows(IllegalArgumentException.class, () -> TradingDayTicker.parseTimeZone("abc"));
    }

    @Test
    void dayWindowIsUtcCalendarDay() {
        Instant noonUtc = Instant.parse("2026-12-16T12:00:00Z");
        TradingDayTicker.Window w = TradingDayTicker.dayWindow(noonUtc, ZoneOffset.UTC);
        assertEquals(Instant.parse("2026-12-16T00:00:00Z").toEpochMilli(), w.openTimeMillis());
        assertEquals(Instant.parse("2026-12-16T23:59:59.999Z").toEpochMilli(), w.closeTimeMillis());
        assertEquals(Duration.ofDays(1), TradingDayTicker.windowLength(w));
    }

    @Test
    void dayWindowRespectsOffset() {
        // 2026-12-16 01:00 UTC == 2026-12-16 09:00 +08 → same local day
        Instant t = Instant.parse("2026-12-16T01:00:00Z");
        TradingDayTicker.Window w = TradingDayTicker.dayWindow(t, ZoneOffset.ofHours(8));
        assertEquals(Instant.parse("2026-12-15T16:00:00Z").toEpochMilli(), w.openTimeMillis());
        assertEquals(Instant.parse("2026-12-16T15:59:59.999Z").toEpochMilli(), w.closeTimeMillis());
    }

    @Test
    void aggregatesFullAndMini() {
        TradingDayTicker.Window w = new TradingDayTicker.Window(1_000L, 2_000L);
        List<TradingDayTicker.Print> prints = List.of(
                new TradingDayTicker.Print(10, new BigDecimal("100"), new BigDecimal("1"), 1100),
                new TradingDayTicker.Print(11, new BigDecimal("110"), new BigDecimal("2"), 1200),
                new TradingDayTicker.Print(12, new BigDecimal("90"), new BigDecimal("1"), 1300));
        Map<String, Object> full = TradingDayTicker.fromTrades("btcusdt", w, prints, "FULL");
        assertEquals("BTCUSDT", full.get("symbol"));
        assertEquals("-10", full.get("priceChange"));
        assertEquals("-10", full.get("priceChangePercent"));
        assertEquals("102.5", full.get("weightedAvgPrice")); // (100+220+90)/4
        assertEquals("100", full.get("openPrice"));
        assertEquals("110", full.get("highPrice"));
        assertEquals("90", full.get("lowPrice"));
        assertEquals("90", full.get("lastPrice"));
        assertEquals("4", full.get("volume"));
        assertEquals("410", full.get("quoteVolume"));
        assertEquals(10L, full.get("firstId"));
        assertEquals(12L, full.get("lastId"));
        assertEquals(3, full.get("count"));
        assertTrue(full.containsKey("priceChange"));

        Map<String, Object> mini = TradingDayTicker.fromTrades("BTCUSDT", w, prints, "MINI");
        assertFalse(mini.containsKey("priceChange"));
        assertFalse(mini.containsKey("count"));
        assertEquals("90", mini.get("lastPrice"));
    }

    @Test
    void emptyTapeZeros() {
        TradingDayTicker.Window w = new TradingDayTicker.Window(1L, 2L);
        Map<String, Object> full = TradingDayTicker.fromTrades("ETHUSDT", w, List.of(), "FULL");
        assertEquals("0", full.get("volume"));
        assertEquals(-1L, full.get("firstId"));
        assertEquals(0, full.get("count"));
    }
}
