package com.exchange.core.order.domain;

import java.math.BigDecimal;

/**
 * Binance Spot stop trigger rules (LAST_PRICE working type).
 *
 * <ul>
 *   <li>STOP_LOSS / STOP_LOSS_LIMIT SELL: last ≤ stopPrice
 *   <li>STOP_LOSS / STOP_LOSS_LIMIT BUY: last ≥ stopPrice
 *   <li>TAKE_PROFIT / TAKE_PROFIT_LIMIT SELL: last ≥ stopPrice
 *   <li>TAKE_PROFIT / TAKE_PROFIT_LIMIT BUY: last ≤ stopPrice
 * </ul>
 */
public final class StopTriggerRules {

    private StopTriggerRules() {}

    public static boolean isStopLimitType(String type) {
        if (type == null) {
            return false;
        }
        String t = type.toUpperCase();
        return "STOP_LOSS_LIMIT".equals(t) || "TAKE_PROFIT_LIMIT".equals(t);
    }

    public static boolean isStopMarketType(String type) {
        if (type == null) {
            return false;
        }
        String t = type.toUpperCase();
        return "STOP_LOSS".equals(t) || "TAKE_PROFIT".equals(t);
    }

    public static boolean isStopType(String type) {
        return isStopLimitType(type) || isStopMarketType(type);
    }

    public static boolean shouldTrigger(String type, String side, BigDecimal stopPrice, BigDecimal lastPrice) {
        if (stopPrice == null || lastPrice == null || lastPrice.signum() <= 0) {
            return false;
        }
        String t = type.toUpperCase();
        String s = side.toUpperCase();
        boolean stopLoss = "STOP_LOSS".equals(t) || "STOP_LOSS_LIMIT".equals(t);
        boolean takeProfit = "TAKE_PROFIT".equals(t) || "TAKE_PROFIT_LIMIT".equals(t);
        if (stopLoss) {
            return "SELL".equals(s)
                    ? lastPrice.compareTo(stopPrice) <= 0
                    : lastPrice.compareTo(stopPrice) >= 0;
        }
        if (takeProfit) {
            return "SELL".equals(s)
                    ? lastPrice.compareTo(stopPrice) >= 0
                    : lastPrice.compareTo(stopPrice) <= 0;
        }
        return false;
    }
}
