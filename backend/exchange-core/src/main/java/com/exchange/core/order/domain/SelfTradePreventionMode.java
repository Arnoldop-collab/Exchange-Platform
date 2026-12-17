package com.exchange.core.order.domain;

import com.exchange.core.common.api.BusinessException;
import java.util.Set;
import org.springframework.http.HttpStatus;

/** Binance Spot {@code selfTradePreventionMode} on place order. */
public final class SelfTradePreventionMode {

    private static final Set<String> SUPPORTED =
            Set.of("NONE", "EXPIRE_TAKER", "EXPIRE_MAKER", "EXPIRE_BOTH", "DECREMENT");

    private SelfTradePreventionMode() {}

    /** @return null when absent (engine default); otherwise a canonical mode name */
    public static String normalizeOptional(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String mode = raw.trim().toUpperCase();
        if (!SUPPORTED.contains(mode)) {
            throw new BusinessException(
                    "INVALID_STP_MODE",
                    "selfTradePreventionMode must be one of " + SUPPORTED,
                    HttpStatus.BAD_REQUEST);
        }
        return mode;
    }
}
