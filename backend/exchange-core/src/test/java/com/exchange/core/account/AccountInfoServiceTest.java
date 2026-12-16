package com.exchange.core.account;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class AccountInfoServiceTest {

    @Test
    void convertsBpsToBinanceRateString() {
        assertEquals("0.001", AccountInfoService.rateFromBps(10));
        assertEquals("0", AccountInfoService.rateFromBps(0));
        assertEquals("0.0015", AccountInfoService.rateFromBps(15));
    }
}
