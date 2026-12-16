package com.exchange.core.order.domain;

import com.exchange.core.common.api.BusinessException;
import java.time.Clock;
import java.time.Instant;
import org.springframework.http.HttpStatus;

/**
 * Binance Spot GTD validation: {@code timeInForce=GTD} requires {@code goodTillDate} (epoch ms).
 *
 * <p>LOCAL: LIMIT only; must be at least {@link #MIN_AHEAD_MS} in the future.
 */
public final class GtdRules {

    /** Binance-style minimum lead time before expiry. */
    public static final long MIN_AHEAD_MS = 60_000L;

    private GtdRules() {}

    /**
     * @return canonical goodTillDate epoch ms when GTD; otherwise null
     */
    public static Long validateAndCanonical(String type, String tif, Long goodTillDate) {
        return validateAndCanonical(type, tif, goodTillDate, Clock.systemUTC());
    }

    static Long validateAndCanonical(String type, String tif, Long goodTillDate, Clock clock) {
        boolean gtd = tif != null && "GTD".equalsIgnoreCase(tif.trim());
        if (!gtd) {
            if (goodTillDate != null) {
                throw new BusinessException(
                        "PARAM_EXCEPTION",
                        "goodTillDate is only valid when timeInForce=GTD",
                        HttpStatus.BAD_REQUEST);
            }
            return null;
        }
        String ot = type == null ? "" : type.trim().toUpperCase();
        if (!"LIMIT".equals(ot)) {
            throw new BusinessException(
                    "UNSUPPORTED_TIF",
                    "GTD is only supported on LIMIT orders in LOCAL",
                    HttpStatus.BAD_REQUEST);
        }
        if (goodTillDate == null) {
            throw new BusinessException(
                    "PARAM_EXCEPTION", "goodTillDate required when timeInForce=GTD", HttpStatus.BAD_REQUEST);
        }
        if (goodTillDate <= 0) {
            throw new BusinessException(
                    "PARAM_EXCEPTION", "goodTillDate must be a positive epoch millis", HttpStatus.BAD_REQUEST);
        }
        long now = clock.millis();
        if (goodTillDate < now + MIN_AHEAD_MS) {
            throw new BusinessException(
                    "PARAM_EXCEPTION",
                    "goodTillDate must be at least " + MIN_AHEAD_MS + "ms in the future",
                    HttpStatus.BAD_REQUEST);
        }
        // Round-trip sanity: Instant must accept the millis.
        Instant.ofEpochMilli(goodTillDate);
        return goodTillDate;
    }
}
