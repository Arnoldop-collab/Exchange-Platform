package com.exchange.matching.persistence;

/** Self-trade prevention aligned with Binance Spot public STP modes. */
public enum StpMode {
    /** Allow matching against the same account (LOCAL only; ledger must tolerate). */
    NONE,
    /** Expire the taker when it would trade against the same account. */
    EXPIRE_TAKER,
    /** Cancel the resting maker(s) that would self-trade; taker continues. */
    EXPIRE_MAKER,
    /** Cancel the resting maker and expire the taker. */
    EXPIRE_BOTH,
    /**
     * Reduce available qty on both sides by the prevented match amount; the smaller order expires
     * (or both if equal). Binance Spot {@code DECREMENT}.
     */
    DECREMENT;

    /** @return null when blank (caller should fall back to engine default). */
    public static StpMode parseOptional(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return StpMode.valueOf(raw.trim().toUpperCase());
    }
}
