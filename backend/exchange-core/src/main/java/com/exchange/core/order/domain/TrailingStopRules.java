package com.exchange.core.order.domain;

import com.exchange.core.common.api.BusinessException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.http.HttpStatus;

/**
 * Binance Spot trailing-stop semantics (LAST_PRICE + trailingDelta in BIPs).
 *
 * <p>1 BIP = 0.01% of the tracked extreme. Once armed:
 * <ul>
 *   <li>SELL: track maximum; trigger when last ≤ extreme × (1 − delta/10000)
 *   <li>BUY: track minimum; trigger when last ≥ extreme × (1 + delta/10000)
 * </ul>
 *
 * <p>Optional {@code stopPrice} arms tracking via {@link StopTriggerRules}; without it, arming
 * starts on the first post-place last-price tick.
 *
 * <p>TRAILING_DELTA filter bands (LOCAL defaults):
 * <ul>
 *   <li>above: STOP_LOSS BUY / TAKE_PROFIT SELL
 *   <li>below: STOP_LOSS SELL / TAKE_PROFIT BUY
 * </ul>
 */
public final class TrailingStopRules {

    /** LOCAL TRAILING_DELTA defaults (typical Spot BTCUSDT-style band). */
    public static final long MIN_TRAILING_ABOVE_DELTA = 10L;
    public static final long MAX_TRAILING_ABOVE_DELTA = 2000L;
    public static final long MIN_TRAILING_BELOW_DELTA = 10L;
    public static final long MAX_TRAILING_BELOW_DELTA = 2000L;

    private static final BigDecimal TEN_THOUSAND = BigDecimal.valueOf(10_000L);
    private static final int MATH_SCALE = 18;

    private TrailingStopRules() {}

    /** Whether this stop type+side uses the aboveDelta filter band. */
    public static boolean usesAboveDeltaBand(String type, String side) {
        String t = type == null ? "" : type.toUpperCase();
        String s = side == null ? "" : side.toUpperCase();
        boolean stopLoss = t.startsWith("STOP_LOSS");
        boolean takeProfit = t.startsWith("TAKE_PROFIT");
        if (stopLoss && "BUY".equals(s)) {
            return true;
        }
        if (takeProfit && "SELL".equals(s)) {
            return true;
        }
        return false;
    }

    public static void validateTrailingDelta(String type, String side, Long trailingDelta) {
        if (trailingDelta == null) {
            return;
        }
        if (trailingDelta <= 0) {
            throw new BusinessException(
                    "TRAILING_DELTA", "trailingDelta must be a positive BIP integer", HttpStatus.BAD_REQUEST);
        }
        boolean above = usesAboveDeltaBand(type, side);
        long min = above ? MIN_TRAILING_ABOVE_DELTA : MIN_TRAILING_BELOW_DELTA;
        long max = above ? MAX_TRAILING_ABOVE_DELTA : MAX_TRAILING_BELOW_DELTA;
        if (trailingDelta < min || trailingDelta > max) {
            throw new BusinessException(
                    "TRAILING_DELTA",
                    "trailingDelta out of filter range [" + min + "," + max + "]",
                    HttpStatus.BAD_REQUEST);
        }
    }

    /** Favorable extreme update: SELL → max, BUY → min. */
    public static BigDecimal updateExtreme(String side, BigDecimal extreme, BigDecimal lastPrice) {
        if (lastPrice == null || lastPrice.signum() <= 0) {
            return extreme;
        }
        if (extreme == null) {
            return lastPrice;
        }
        if ("SELL".equalsIgnoreCase(side)) {
            return lastPrice.compareTo(extreme) > 0 ? lastPrice : extreme;
        }
        return lastPrice.compareTo(extreme) < 0 ? lastPrice : extreme;
    }

    /**
     * True when the adverse move from {@code extreme} reaches {@code trailingDelta} BIPs.
     */
    public static boolean shouldTrailTrigger(String side, BigDecimal extreme, BigDecimal lastPrice, long trailingDelta) {
        if (extreme == null || lastPrice == null || lastPrice.signum() <= 0 || trailingDelta <= 0) {
            return false;
        }
        BigDecimal fraction = BigDecimal.valueOf(trailingDelta).divide(TEN_THOUSAND, MATH_SCALE, RoundingMode.HALF_UP);
        if ("SELL".equalsIgnoreCase(side)) {
            BigDecimal floor = extreme.multiply(BigDecimal.ONE.subtract(fraction)).setScale(MATH_SCALE, RoundingMode.HALF_UP);
            return lastPrice.compareTo(floor) <= 0;
        }
        BigDecimal ceiling = extreme.multiply(BigDecimal.ONE.add(fraction)).setScale(MATH_SCALE, RoundingMode.HALF_UP);
        return lastPrice.compareTo(ceiling) >= 0;
    }
}
