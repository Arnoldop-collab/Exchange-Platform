package com.exchange.core.market;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class RollingWindowTickerTest {

    @Test
    void parsesSupportedWindowSizes() {
        assertEquals(Duration.ofMinutes(1), RollingWindowTicker.parseWindowSize("1m"));
        assertEquals(Duration.ofMinutes(59), RollingWindowTicker.parseWindowSize("59m"));
        assertEquals(Duration.ofHours(1), RollingWindowTicker.parseWindowSize("1h"));
        assertEquals(Duration.ofHours(23), RollingWindowTicker.parseWindowSize("23h"));
        assertEquals(Duration.ofDays(1), RollingWindowTicker.parseWindowSize("1d"));
        assertEquals(Duration.ofDays(7), RollingWindowTicker.parseWindowSize("7d"));
        assertEquals(Duration.ofDays(1), RollingWindowTicker.parseWindowSize(null));
    }

    @Test
    void rejectsCombinedOrOutOfRange() {
        assertThrows(IllegalArgumentException.class, () -> RollingWindowTicker.parseWindowSize("1d2h"));
        assertThrows(IllegalArgumentException.class, () -> RollingWindowTicker.parseWindowSize("60m"));
        assertThrows(IllegalArgumentException.class, () -> RollingWindowTicker.parseWindowSize("24h"));
        assertThrows(IllegalArgumentException.class, () -> RollingWindowTicker.parseWindowSize("8d"));
        assertThrows(IllegalArgumentException.class, () -> RollingWindowTicker.parseWindowSize("0m"));
    }

    @Test
    void floorsOpenTimeToMinuteBoundary() {
        // Binance example: close 1641287867099, window 1d → open 1641201420000
        Instant close = Instant.ofEpochMilli(1_641_287_867_099L);
        TradingDayTicker.Window w =
                RollingWindowTicker.rollingWindow(close, Duration.ofDays(1));
        assertEquals(1_641_287_867_099L, w.closeTimeMillis());
        assertEquals(1_641_201_420_000L, w.openTimeMillis());
        assertTrue(w.closeTimeMillis() - w.openTimeMillis() >= Duration.ofDays(1).toMillis());
        assertTrue(w.closeTimeMillis() - w.openTimeMillis() < Duration.ofDays(1).toMillis() + 60_000L);
    }
}
