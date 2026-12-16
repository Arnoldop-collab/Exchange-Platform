package com.exchange.core.order.domain;

import com.exchange.core.common.api.BusinessException;
import java.util.Set;
import org.springframework.http.HttpStatus;

/**
 * Optional {@code type} filter for openOrders list/cancel (LOCAL extension beyond Binance Spot
 * openOrders params; mirrors supported OMS ord_type values).
 */
public final class OpenOrderType {

    private static final Set<String> SUPPORTED = Set.of(
            "LIMIT",
            "LIMIT_MAKER",
            "MARKET",
            "STOP_LOSS",
            "TAKE_PROFIT",
            "STOP_LOSS_LIMIT",
            "TAKE_PROFIT_LIMIT");

    private OpenOrderType() {}

    /** @return null when absent; otherwise a canonical ord_type */
    public static String normalizeOptional(String type) {
        if (type == null || type.isBlank()) {
            return null;
        }
        String t = type.trim().toUpperCase();
        if (!SUPPORTED.contains(t)) {
            throw new BusinessException(
                    "INVALID_TYPE",
                    "type must be one of " + SUPPORTED + " when provided",
                    HttpStatus.BAD_REQUEST);
        }
        return t;
    }
}
