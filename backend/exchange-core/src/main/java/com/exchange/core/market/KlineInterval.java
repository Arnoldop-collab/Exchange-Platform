package com.exchange.core.market;

import com.exchange.core.common.api.BusinessException;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import org.springframework.http.HttpStatus;

/**
 * LOCAL kline intervals aligned with Binance Spot public interval names (UTC buckets).
 * Subset: fixed-second periods plus {@code 1d}/{@code 1w}/{@code 1M} calendar buckets.
 * Note: {@code 1m} is one minute; {@code 1M} is one month (Binance naming).
 */
public final class KlineInterval {

    public static final List<String> SUPPORTED =
            List.of("1m", "3m", "5m", "15m", "30m", "1h", "2h", "4h", "1d", "1w", "1M");

    private KlineInterval() {}

    public static String requireSupported(String raw) {
        String iv = raw == null || raw.isBlank() ? "1m" : raw.trim();
        if (!SUPPORTED.contains(iv)) {
            throw new BusinessException(
                    "INVALID_INTERVAL",
                    "Supported intervals: " + String.join(", ", SUPPORTED),
                    HttpStatus.BAD_REQUEST);
        }
        return iv;
    }

    /** Floor trade time to candle open Instant for the interval (UTC). */
    public static Instant bucketOpen(Instant tradedAt, String interval) {
        String iv = requireSupported(interval);
        return switch (iv) {
            case "1d" -> {
                LocalDate d = tradedAt.atZone(ZoneOffset.UTC).toLocalDate();
                yield d.atStartOfDay(ZoneOffset.UTC).toInstant();
            }
            case "1w" -> {
                LocalDate d = tradedAt.atZone(ZoneOffset.UTC).toLocalDate();
                LocalDate monday = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                yield monday.atStartOfDay(ZoneOffset.UTC).toInstant();
            }
            case "1M" -> {
                LocalDate d = tradedAt.atZone(ZoneOffset.UTC).toLocalDate().withDayOfMonth(1);
                yield d.atStartOfDay(ZoneOffset.UTC).toInstant();
            }
            default -> {
                long periodSec = periodSeconds(iv);
                long epochSec = tradedAt.getEpochSecond();
                long openSec = (epochSec / periodSec) * periodSec;
                yield Instant.ofEpochSecond(openSec);
            }
        };
    }

    static long periodSeconds(String interval) {
        return switch (interval) {
            case "1m" -> 60L;
            case "3m" -> 180L;
            case "5m" -> 300L;
            case "15m" -> 900L;
            case "30m" -> 1800L;
            case "1h" -> 3600L;
            case "2h" -> 7200L;
            case "4h" -> 14400L;
            default -> throw new IllegalArgumentException("not a fixed-second interval: " + interval);
        };
    }
}
