package com.exchange.core.common.ratelimit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RateLimitServiceTest {

    @Test
    void rejectsWhenWeightExceeded() {
        RateLimitProperties props = new RateLimitProperties();
        props.setEnabled(true);
        props.setRequestsPerMinute(10);
        props.setDefaultWeight(1);
        props.setOrderWeight(5);
        RateLimitService svc = new RateLimitService(props);

        assertTrue(svc.tryAcquire("ip:1", 5).allowed());
        assertTrue(svc.tryAcquire("ip:1", 5).allowed());
        var denied = svc.tryAcquire("ip:1", 1);
        assertFalse(denied.allowed());
        assertEquals(10, denied.usedWeight());
        assertEquals(10, denied.limit());
    }

    @Test
    void orderPathUsesHigherWeight() {
        RateLimitProperties props = new RateLimitProperties();
        props.setOrderWeight(5);
        props.setDefaultWeight(1);
        RateLimitService svc = new RateLimitService(props);
        assertEquals(5, svc.weightFor("POST", "/api/v1/order"));
        assertEquals(1, svc.weightFor("GET", "/api/v1/balances"));
        assertEquals(1, svc.weightFor("GET", "/api/v1/bnbBurn"));
        assertEquals(1, svc.weightFor("POST", "/api/v1/sapi/bnbBurn"));
        assertEquals(10, svc.weightFor("GET", "/api/v1/capital/withdraw/quota"));
        assertEquals(1, svc.weightFor("GET", "/api/v1/account/info"));
        assertEquals(1, svc.weightFor("POST", "/api/v1/account/enableFastWithdrawSwitch"));
        assertEquals(1, svc.weightFor("POST", "/api/v1/account/disableFastWithdrawSwitch"));
        assertEquals(40, svc.weightFor("POST", "/api/v1/convert/limit/placeOrder"));
        assertEquals(40, svc.weightFor("POST", "/api/v1/convert/limit/cancelOrder"));
        assertEquals(40, svc.weightFor("GET", "/api/v1/convert/limit/queryOpenOrders"));
        assertEquals(1, svc.weightFor("POST", "/api/v1/capital/deposit/credit-apply"));
        assertEquals(
                40,
                svc.weightFor(
                        "GET", "/api/v1/asset/ledger-transfer/cloud-mining/queryByPage"));
        assertEquals(40, svc.weightFor("GET", "/api/v1/asset/wallet/balance"));
        assertEquals(40, svc.weightFor("GET", "/api/v1/spot/delist-schedule"));
        assertEquals(40, svc.weightFor("GET", "/api/v1/spot/open-symbol-list"));
        assertEquals(1, svc.weightFor("POST", "/api/v1/asset/dust-convert/query-convertible-assets"));
        assertEquals(10, svc.weightFor("POST", "/api/v1/asset/dust-convert/convert"));
        assertEquals(5, svc.weightFor("POST", "/api/v1/asset/convert-transfer"));
        assertEquals(5, svc.weightFor("GET", "/api/v1/asset/convert-transfer/queryByPage"));
        assertEquals(40, svc.weightFor("GET", "/api/v1/capital/contract/convertible-coins"));
        assertEquals(40, svc.weightFor("POST", "/api/v1/capital/contract/convertible-coins"));
        assertEquals(40, svc.weightFor("GET", "/api/v1/asset/custody/transfer-history"));
        assertEquals(1, svc.weightFor("POST", "/api/v1/sub-account/virtualSubAccount"));
        assertEquals(1, svc.weightFor("GET", "/api/v1/sub-account/list"));
        assertEquals(10, svc.weightFor("GET", "/api/v1/sub-account/status"));
        assertEquals(40, svc.weightFor("GET", "/api/v1/sapi/v3/sub-account/assets"));
        assertEquals(40, svc.weightFor("GET", "/api/v1/sapi/v4/sub-account/assets"));
        assertEquals(1, svc.weightFor("GET", "/api/v1/sub-account/spotSummary"));
        assertEquals(1, svc.weightFor("POST", "/api/v1/sub-account/universalTransfer"));
        assertEquals(1, svc.weightFor("GET", "/api/v1/sub-account/sub/transfer/history"));
        assertEquals(1, svc.weightFor("GET", "/api/v1/capital/deposit/subAddress"));
        assertEquals(1, svc.weightFor("GET", "/api/v1/capital/deposit/subHisrec"));
    }
}
