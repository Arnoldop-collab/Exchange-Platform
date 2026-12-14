package com.exchange.matching.persistence;

/** Self-trade prevention aligned with Binance Spot public STP modes (subset). */
public enum StpMode {
    NONE,
    /** Cancel the taker when it would trade against the same account. */
    EXPIRE_TAKER
}
