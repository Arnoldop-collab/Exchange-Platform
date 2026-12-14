package com.exchange.core.ledger;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class Money {

    private Money() {}

    public static BigDecimal requirePositive(BigDecimal amount, int scale) {
        if (amount == null) {
            throw new IllegalArgumentException("amount is required");
        }
        BigDecimal normalized = amount.setScale(scale, RoundingMode.HALF_UP);
        if (normalized.signum() <= 0) {
            throw new IllegalArgumentException("amount must be positive");
        }
        return normalized;
    }

    public static BigDecimal normalize(BigDecimal amount, int scale) {
        return amount.setScale(scale, RoundingMode.HALF_UP);
    }

    public static boolean isZero(BigDecimal amount) {
        return amount == null || amount.signum() == 0;
    }
}
