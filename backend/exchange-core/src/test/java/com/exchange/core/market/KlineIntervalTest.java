package com.exchange.core.market;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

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
    void bucketsOneHour() {
        Instant t = Instant.parse("2026-12-16T04:17:42Z");
        Instant open = KlineInterval.bucketOpen(t, "1h");
        assertEquals(Instant.parse("2026-12-16T04:00:00Z"), open);
    }

    @Test
    void rejectsUnknownInterval() {
        assertThrows(BusinessException.class, () -> KlineInterval.requireSupported("3m"));
    }
}
