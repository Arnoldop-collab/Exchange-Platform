package com.exchange.core.market;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.exchange.core.common.api.BusinessException;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class KlineIntervalTest {

    @Test
    void bucketsFiveMinute() {
        Instant t = Instant.parse("2026-12-16T04:17:42Z");
        Instant open = KlineInterval.bucketOpen(t, "5m");
        assertEquals(Instant.parse("2026-12-16T04:15:00Z"), open);
    }

    @Test
    void bucketsThreeMinute() {
        Instant t = Instant.parse("2026-12-16T04:17:42Z");
        Instant open = KlineInterval.bucketOpen(t, "3m");
        assertEquals(Instant.parse("2026-12-16T04:15:00Z"), open);
    }

    @Test
    void bucketsFourHour() {
        Instant t = Instant.parse("2026-12-16T05:17:42Z");
        Instant open = KlineInterval.bucketOpen(t, "4h");
        assertEquals(Instant.parse("2026-12-16T04:00:00Z"), open);
    }

    @Test
    void bucketsOneHour() {
        Instant t = Instant.parse("2026-12-16T04:17:42Z");
        Instant open = KlineInterval.bucketOpen(t, "1h");
        assertEquals(Instant.parse("2026-12-16T04:00:00Z"), open);
    }

    @Test
    void bucketsOneDayUtc() {
        Instant t = Instant.parse("2026-12-16T18:17:42Z");
        Instant open = KlineInterval.bucketOpen(t, "1d");
        assertEquals(Instant.parse("2026-12-16T00:00:00Z"), open);
    }

    @Test
    void bucketsOneWeekMondayUtc() {
        // Wednesday → Monday of that week
        Instant t = Instant.parse("2026-12-16T18:17:42Z");
        Instant open = KlineInterval.bucketOpen(t, "1w");
        assertEquals(Instant.parse("2026-12-14T00:00:00Z"), open);
    }

    @Test
    void bucketsOneMonthUtc() {
        Instant t = Instant.parse("2026-12-16T18:17:42Z");
        Instant open = KlineInterval.bucketOpen(t, "1M");
        assertEquals(Instant.parse("2026-12-01T00:00:00Z"), open);
    }

    @Test
    void minuteAndMonthAreDistinct() {
        Instant t = Instant.parse("2026-12-16T04:17:42Z");
        assertEquals(Instant.parse("2026-12-16T04:17:00Z"), KlineInterval.bucketOpen(t, "1m"));
        assertEquals(Instant.parse("2026-12-01T00:00:00Z"), KlineInterval.bucketOpen(t, "1M"));
    }

    @Test
    void supportedListIncludesNewIntervals() {
        assertTrue(KlineInterval.SUPPORTED.contains("3m"));
        assertTrue(KlineInterval.SUPPORTED.contains("30m"));
        assertTrue(KlineInterval.SUPPORTED.contains("4h"));
        assertTrue(KlineInterval.SUPPORTED.contains("1d"));
        assertTrue(KlineInterval.SUPPORTED.contains("1w"));
        assertTrue(KlineInterval.SUPPORTED.contains("1M"));
    }

    @Test
    void rejectsUnknownInterval() {
        assertThrows(BusinessException.class, () -> KlineInterval.requireSupported("7m"));
    }
}
