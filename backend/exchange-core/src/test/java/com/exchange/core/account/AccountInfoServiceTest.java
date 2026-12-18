package com.exchange.core.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.Map;
import org.junit.jupiter.api.Test;

class AccountInfoServiceTest {

    @Test
    void convertsBpsToBinanceRateString() {
        assertEquals("0.001", AccountInfoService.rateFromBps(10));
        assertEquals("0", AccountInfoService.rateFromBps(0));
        assertEquals("0.0015", AccountInfoService.rateFromBps(15));
    }

    @Test
    void commissionBodyMapsStandardRates() {
        Map<String, Object> body = AccountInfoService.commissionBody("BTCUSDT", 10, 20);
        assertEquals("BTCUSDT", body.get("symbol"));
        @SuppressWarnings("unchecked")
        Map<String, Object> std = (Map<String, Object>) body.get("standardCommission");
        assertEquals("0.001", std.get("maker"));
        assertEquals("0.002", std.get("taker"));
        assertEquals("0", std.get("buyer"));
        @SuppressWarnings("unchecked")
        Map<String, Object> disc = (Map<String, Object>) body.get("discount");
        assertFalse((Boolean) disc.get("enabledForAccount"));
        assertEquals("0", disc.get("discount"));
    }

    @Test
    void commissionBodyReflectsBnbBurnDiscount() {
        Map<String, Object> body = AccountInfoService.commissionBody("BTCUSDT", 10, 20, true);
        @SuppressWarnings("unchecked")
        Map<String, Object> disc = (Map<String, Object>) body.get("discount");
        assertEquals(true, disc.get("enabledForAccount"));
        assertEquals(true, disc.get("enabledForSymbol"));
        assertEquals(AccountInfoService.BNB_DISCOUNT_ASSET, disc.get("discountAsset"));
        assertEquals(AccountInfoService.BNB_DISCOUNT_RATE, disc.get("discount"));
    }
}
