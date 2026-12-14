package com.exchange.core.ledger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    void requirePositiveNormalizesScale() {
        BigDecimal value = Money.requirePositive(new BigDecimal("10"), 8);
        assertEquals(new BigDecimal("10.00000000"), value);
    }

    @Test
    void requirePositiveRejectsZero() {
        assertThrows(IllegalArgumentException.class, () -> Money.requirePositive(BigDecimal.ZERO, 8));
    }
}
