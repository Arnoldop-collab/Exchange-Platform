package com.exchange.core.clearing;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Spot fee helpers used by clearing (quote-denominated). */
public final class ClearingFees {

    private ClearingFees() {}

    public static BigDecimal quoteAmount(BigDecimal price, BigDecimal qty, int quoteScale) {
        return price.multiply(qty).setScale(Math.max(quoteScale, 8), RoundingMode.HALF_UP);
    }

    public static BigDecimal feeFromNotional(BigDecimal quoteAmount, int feeBps, int quoteScale) {
        if (feeBps <= 0 || quoteAmount.signum() <= 0) {
            return BigDecimal.ZERO.setScale(Math.max(quoteScale, 8), RoundingMode.HALF_UP);
        }
        return quoteAmount
                .multiply(BigDecimal.valueOf(feeBps))
                .divide(BigDecimal.valueOf(10000), Math.max(quoteScale, 8), RoundingMode.HALF_UP);
    }
}
