package com.exchange.core.market;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Binance Spot–style {@code GET /api/v3/ticker} rolling window sizing.
 *
 * <p>{@code openTime} is floored to a minute boundary; effective span may be up to ~59_999ms
 * wider than {@code windowSize}.
 */
public final class RollingWindowTicker {

    private static final Pattern SIZE = Pattern.compile("^([1-9]\\d*)([mhd])$", Pattern.CASE_INSENSITIVE);
    private static final long MINUTE_MS = 60_000L;

    private RollingWindowTicker() {}

    /** Parses {@code 1m..59m}, {@code 1h..23h}, {@code 1d..7d}; default {@code 1d}. */
    public static Duration parseWindowSize(String windowSize) {
        String raw = windowSize == null || windowSize.isBlank() ? "1d" : windowSize.trim();
        Matcher m = SIZE.matcher(raw);
        if (!m.matches()) {
            throw new IllegalArgumentException(
                    "invalid windowSize (use 1m-59m, 1h-23h, or 1d-7d): " + windowSize);
        }
        int n = Integer.parseInt(m.group(1));
        char unit = Character.toLowerCase(m.group(2).charAt(0));
        return switch (unit) {
            case 'm' -> {
                if (n < 1 || n > 59) {
                    throw new IllegalArgumentException("minute windowSize must be 1-59: " + windowSize);
                }
                yield Duration.ofMinutes(n);
            }
            case 'h' -> {
                if (n < 1 || n > 23) {
                    throw new IllegalArgumentException("hour windowSize must be 1-23: " + windowSize);
                }
                yield Duration.ofHours(n);
            }
            case 'd' -> {
                if (n < 1 || n > 7) {
                    throw new IllegalArgumentException("day windowSize must be 1-7: " + windowSize);
                }
                yield Duration.ofDays(n);
            }
            default -> throw new IllegalArgumentException("invalid windowSize: " + windowSize);
        };
    }

    /**
     * @param closeTime request clock (becomes response {@code closeTime})
     * @return window with {@code openTime} floored to minute start
     */
    public static TradingDayTicker.Window rollingWindow(Instant closeTime, Duration windowSize) {
        long closeMs = closeTime.toEpochMilli();
        long rawOpen = closeMs - windowSize.toMillis();
        long openMs = (rawOpen / MINUTE_MS) * MINUTE_MS;
        return new TradingDayTicker.Window(openMs, closeMs);
    }

    public static String normalizeWindowSizeLabel(String windowSize) {
        String raw = windowSize == null || windowSize.isBlank() ? "1d" : windowSize.trim();
        return raw.toLowerCase(Locale.ROOT);
    }
}
