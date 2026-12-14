package com.exchange.core.clearing;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class ClearingFeesTest {

    @Test
    void quoteAmountUsesHalfUpScale() {
        BigDecimal quote = ClearingFees.quoteAmount(new BigDecimal("50000"), new BigDecimal("0.01"), 2);
        assertEquals(new BigDecimal("500.00000000"), quote);
    }

    @Test
    void feeFromNotionalTenBps() {
        BigDecimal fee = ClearingFees.feeFromNotional(new BigDecimal("500.00000000"), 10, 2);
        assertEquals(new BigDecimal("0.50000000"), fee);
    }

    @Test
    void zeroBpsYieldsZeroFee() {
        BigDecimal fee = ClearingFees.feeFromNotional(new BigDecimal("500"), 0, 2);
        assertEquals(0, fee.signum());
    }
}
