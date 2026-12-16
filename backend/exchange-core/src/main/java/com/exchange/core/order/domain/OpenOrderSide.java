package com.exchange.core.order.domain;

import com.exchange.core.common.api.BusinessException;
import org.springframework.http.HttpStatus;

/** Optional BUY/SELL filter for openOrders list/cancel (Binance Spot). */
public final class OpenOrderSide {

    private OpenOrderSide() {}

    /** @return null when absent; otherwise BUY or SELL */
    public static String normalizeOptional(String side) {
        if (side == null || side.isBlank()) {
            return null;
        }
        String s = side.trim().toUpperCase();
        if (!"BUY".equals(s) && !"SELL".equals(s)) {
            throw new BusinessException(
                    "INVALID_SIDE", "side must be BUY or SELL when provided", HttpStatus.BAD_REQUEST);
        }
        return s;
    }
}
