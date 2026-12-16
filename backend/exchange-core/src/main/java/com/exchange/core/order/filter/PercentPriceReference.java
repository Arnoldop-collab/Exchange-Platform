package com.exchange.core.order.filter;

import java.math.BigDecimal;

/**
 * Resolves the reference price for Binance Spot {@code PERCENT_PRICE}.
 *
 * <p>When {@code avgPriceMins > 0} and a positive VWAP is available, VWAP wins; otherwise fall
 * back to book/last (or null to skip the band during bootstrap).
 */
public final class PercentPriceReference {

    private PercentPriceReference() {}

    public static BigDecimal resolve(SymbolRules rules, BigDecimal vwap, BigDecimal bookOrLast) {
        if (rules != null && rules.avgPriceMins() > 0 && vwap != null && vwap.signum() > 0) {
            return vwap;
        }
        if (bookOrLast != null && bookOrLast.signum() > 0) {
            return bookOrLast;
        }
        return null;
    }
}
