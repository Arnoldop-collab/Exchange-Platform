package com.exchange.matching.engine;

/** Binance Spot–style timeInForce for LIMIT orders. */
public enum TimeInForce {
    GTC,
    IOC,
    FOK;

    public static TimeInForce parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return GTC;
        }
        return TimeInForce.valueOf(raw.trim().toUpperCase());
    }
}
