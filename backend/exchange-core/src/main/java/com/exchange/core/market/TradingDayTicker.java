package com.exchange.core.market;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Binance Spot–style {@code GET /api/v3/ticker/tradingDay} window + aggregation (LOCAL tape).
 */
public final class TradingDayTicker {

    private static final Pattern TZ =
            Pattern.compile("^([+-]?)(\\d{1,2})(?::(\\d{2}))?$");

    private TradingDayTicker() {}

    public record Print(long id, BigDecimal price, BigDecimal qty, long tradedAtMillis) {}

    public record Window(long openTimeMillis, long closeTimeMillis) {}

    /**
     * Parses Binance {@code timeZone} values: {@code 0}, {@code 8}, {@code -1:00}, {@code 05:45}.
     *
     * @return offset from UTC
     */
    public static ZoneOffset parseTimeZone(String timeZone) {
        String raw = timeZone == null || timeZone.isBlank() ? "0" : timeZone.trim();
        Matcher m = TZ.matcher(raw);
        if (!m.matches()) {
            throw new IllegalArgumentException("invalid timeZone: " + timeZone);
        }
        String sign = m.group(1);
        int hours = Integer.parseInt(m.group(2));
        int minutes = m.group(3) == null ? 0 : Integer.parseInt(m.group(3));
        if (hours > 14 || minutes > 59) {
            throw new IllegalArgumentException("invalid timeZone: " + timeZone);
        }
        int total = hours * 60 + minutes;
        if ("-".equals(sign)) {
            total = -total;
        }
        return ZoneOffset.ofTotalSeconds(total * 60);
    }

    /** Trading day [open, close] containing {@code now} in the given offset zone. */
    public static Window dayWindow(Instant now, ZoneOffset offset) {
        LocalDate day = now.atOffset(offset).toLocalDate();
        Instant open = day.atStartOfDay().toInstant(offset);
        Instant closeExclusive = day.plusDays(1).atStartOfDay().toInstant(offset);
        long closeInclusive = closeExclusive.toEpochMilli() - 1;
        return new Window(open.toEpochMilli(), closeInclusive);
    }

    public static Map<String, Object> fromTrades(
            String symbol, Window window, List<Print> trades, String type) {
        String t = type == null || type.isBlank() ? "FULL" : type.trim().toUpperCase(Locale.ROOT);
        boolean mini = "MINI".equals(t);
        if (!mini && !"FULL".equals(t)) {
            throw new IllegalArgumentException("type must be FULL or MINI");
        }

        BigDecimal open = BigDecimal.ZERO;
        BigDecimal high = BigDecimal.ZERO;
        BigDecimal low = BigDecimal.ZERO;
        BigDecimal last = BigDecimal.ZERO;
        BigDecimal volume = BigDecimal.ZERO;
        BigDecimal quoteVolume = BigDecimal.ZERO;
        long firstId = -1L;
        long lastId = -1L;
        int count = 0;

        if (trades != null) {
            for (Print p : trades) {
                if (p == null || p.price() == null || p.qty() == null) {
                    continue;
                }
                if (p.price().signum() <= 0 || p.qty().signum() <= 0) {
                    continue;
                }
                if (count == 0) {
                    open = p.price();
                    high = p.price();
                    low = p.price();
                    firstId = p.id();
                } else {
                    if (p.price().compareTo(high) > 0) {
                        high = p.price();
                    }
                    if (p.price().compareTo(low) < 0) {
                        low = p.price();
                    }
                }
                last = p.price();
                lastId = p.id();
                volume = volume.add(p.qty());
                quoteVolume = quoteVolume.add(p.price().multiply(p.qty()));
                count++;
            }
        }

        BigDecimal priceChange = last.subtract(open);
        BigDecimal priceChangePercent = BigDecimal.ZERO;
        if (open.signum() > 0) {
            priceChangePercent = priceChange
                    .multiply(BigDecimal.valueOf(100))
                    .divide(open, 3, RoundingMode.HALF_UP);
        }
        BigDecimal weightedAvg = BigDecimal.ZERO;
        if (volume.signum() > 0) {
            weightedAvg = quoteVolume.divide(volume, 8, RoundingMode.HALF_UP);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("symbol", symbol.toUpperCase(Locale.ROOT));
        if (!mini) {
            out.put("priceChange", plain(priceChange));
            out.put("priceChangePercent", plain(priceChangePercent));
            out.put("weightedAvgPrice", plain(weightedAvg));
        }
        out.put("openPrice", plain(open));
        out.put("highPrice", plain(high));
        out.put("lowPrice", plain(low));
        out.put("lastPrice", plain(last));
        out.put("volume", plain(volume));
        out.put("quoteVolume", plain(quoteVolume));
        out.put("openTime", window.openTimeMillis());
        out.put("closeTime", window.closeTimeMillis());
        if (!mini) {
            out.put("firstId", firstId);
            out.put("lastId", lastId);
            out.put("count", count);
        }
        out.put("source", "LOCAL");
        return out;
    }

    /** Duration of a trading day window (always ~24h). */
    public static Duration windowLength(Window w) {
        return Duration.ofMillis(w.closeTimeMillis() - w.openTimeMillis() + 1);
    }

    private static String plain(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString();
    }
}
