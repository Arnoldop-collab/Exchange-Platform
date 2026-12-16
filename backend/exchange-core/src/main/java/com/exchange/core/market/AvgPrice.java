package com.exchange.core.market;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Binance Spot–style average price: volume-weighted mean over a lookback window.
 */
public final class AvgPrice {

    private AvgPrice() {}

    public record TradePrint(BigDecimal price, BigDecimal qty, long tradedAtMillis) {}

    /**
     * @param mins lookback minutes (Binance default 5)
     * @param trades prints inside the window (caller filters)
     * @param closeTimeMillis latest trade time in window, or window end if empty
     */
    public static Map<String, Object> fromTrades(int mins, List<TradePrint> trades, long closeTimeMillis) {
        int safeMins = Math.max(mins, 1);
        Map<String, Object> out = new HashMap<>();
        out.put("mins", safeMins);
        out.put("closeTime", closeTimeMillis);
        if (trades == null || trades.isEmpty()) {
            out.put("price", null);
            return out;
        }
        BigDecimal notional = BigDecimal.ZERO;
        BigDecimal volume = BigDecimal.ZERO;
        for (TradePrint t : trades) {
            if (t.price() == null || t.qty() == null || t.qty().signum() <= 0 || t.price().signum() <= 0) {
                continue;
            }
            notional = notional.add(t.price().multiply(t.qty()));
            volume = volume.add(t.qty());
        }
        if (volume.signum() <= 0) {
            out.put("price", null);
            return out;
        }
        // Binance returns a decimal string; keep up to 18 dp then strip.
        BigDecimal avg = notional.divide(volume, 18, RoundingMode.HALF_UP).stripTrailingZeros();
        out.put("price", avg.toPlainString());
        return out;
    }
}
