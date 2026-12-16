package com.exchange.matching.engine;

/** Binance Spot–style timeInForce for LIMIT orders. */
public enum TimeInForce {
    GTC,
    /** Good Till Date: rests like GTC; OMS expires at goodTillDate. */
    GTD,
    IOC,
    FOK,
    /** Post-only (LIMIT_MAKER): reject/expire if the order would take liquidity. */
    GTX;

    public static TimeInForce parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return GTC;
        }
        return TimeInForce.valueOf(raw.trim().toUpperCase());
    }
}
