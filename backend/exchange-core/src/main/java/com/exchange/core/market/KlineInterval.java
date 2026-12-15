package com.exchange.core.market;

import com.exchange.core.common.api.BusinessException;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;

/** Supported LOCAL kline intervals aligned with Binance Spot public interval names. */
public final class KlineInterval {

    public static final List<String> SUPPORTED = List.of("1m", "5m", "15m", "1h");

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

    /** Floor trade time to candle open Instant for the interval. */
    public static Instant bucketOpen(Instant tradedAt, String interval) {
        String iv = requireSupported(interval);
        long periodSec =
                switch (iv) {
                    case "1m" -> 60L;
                    case "5m" -> 300L;
                    case "15m" -> 900L;
                    case "1h" -> 3600L;
                    default -> 60L;
                };
        long epochSec = tradedAt.getEpochSecond();
        long openSec = (epochSec / periodSec) * periodSec;
        return Instant.ofEpochSecond(openSec);
    }
}
