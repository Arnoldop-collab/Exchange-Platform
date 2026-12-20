package com.exchange.core.common.ratelimit;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * In-memory sliding-window weight limiter (LOCAL). Not multi-instance; Redis needed for HA.
 */
@Service
public class RateLimitService {

    public record Decision(boolean allowed, int usedWeight, int limit, long retryAfterMs) {}

    private final RateLimitProperties props;
    private final ConcurrentHashMap<String, Deque<long[]>> windows = new ConcurrentHashMap<>();

    public RateLimitService(RateLimitProperties props) {
        this.props = props;
    }

    public Decision tryAcquire(String bucketKey, int weight) {
        if (!props.isEnabled()) {
            return new Decision(true, 0, props.getRequestsPerMinute(), 0);
        }
        int limit = Math.max(1, props.getRequestsPerMinute());
        int w = Math.max(1, weight);
        long now = System.currentTimeMillis();
        long windowMs = 60_000L;

        Deque<long[]> q = windows.computeIfAbsent(bucketKey, k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && q.peekFirst()[0] <= now - windowMs) {
                q.removeFirst();
            }
            int used = 0;
            for (long[] e : q) {
                used += (int) e[1];
            }
            if (used + w > limit) {
                long retryAfter = q.isEmpty() ? windowMs : Math.max(1, q.peekFirst()[0] + windowMs - now);
                return new Decision(false, used, limit, retryAfter);
            }
            q.addLast(new long[] {now, w});
            return new Decision(true, used + w, limit, 0);
        }
    }

    /** Current used weight in the sliding window (does not acquire). */
    public int currentUsedWeight(String bucketKey) {
        if (!props.isEnabled() || bucketKey == null) {
            return 0;
        }
        long now = System.currentTimeMillis();
        long windowMs = 60_000L;
        Deque<long[]> q = windows.get(bucketKey);
        if (q == null) {
            return 0;
        }
        synchronized (q) {
            while (!q.isEmpty() && q.peekFirst()[0] <= now - windowMs) {
                q.removeFirst();
            }
            int used = 0;
            for (long[] e : q) {
                used += (int) e[1];
            }
            return used;
        }
    }

    public int weightFor(String method, String path) {
        String m = method == null ? "GET" : method.toUpperCase();
        String p = path == null ? "" : path;
        // Binance Spot GET /api/v3/myFilters weight = 40
        if ("GET".equals(m) && (p.equals("/api/v1/myFilters") || p.startsWith("/api/v1/myFilters?"))) {
            return Math.max(props.getDefaultWeight(), 40);
        }
        // Binance Spot GET /sapi/v1/account/apiTradingStatus|apiRestrictions weight = 1
        if ("GET".equals(m)
                && (p.contains("/account/apiTradingStatus")
                        || p.contains("/account/apiRestrictions")
                        || p.contains("/sapi/account/apiTradingStatus")
                        || p.contains("/sapi/account/apiRestrictions"))) {
            return 1;
        }
        // Binance Spot GET|POST /sapi/v1/bnbBurn weight(IP) = 1
        if (p.contains("/bnbBurn") || p.contains("/sapi/bnbBurn")) {
            return 1;
        }
        // Binance Spot GET /sapi/v1/system/status weight = 1
        if ("GET".equals(m) && (p.contains("/system/status"))) {
            return 1;
        }
        // Binance Spot GET /sapi/v1/asset/tradeFee|assetDetail|dribblet weight = 1
        if ("GET".equals(m)
                && (p.contains("/asset/tradeFee")
                        || p.contains("/asset/assetDetail")
                        || p.contains("/asset/dribblet"))) {
            return 1;
        }
        // Binance Spot POST /sapi/v3/asset/getUserAsset weight = 5
        if ("POST".equals(m) && p.contains("/asset/getUserAsset")) {
            return Math.max(props.getDefaultWeight(), 5);
        }
        // Binance Spot POST /sapi/v1/asset/transfer weight(UID)=900 (LOCAL cap 40)
        if ("POST".equals(m)
                && (p.equals("/api/v1/asset/transfer")
                        || p.equals("/api/v1/sapi/asset/transfer")
                        || p.startsWith("/api/v1/asset/transfer?")
                        || (p.contains("/sapi/asset/transfer") && !p.contains("convert-transfer")))) {
            // distinguish GET vs POST by method; GET history weight = 1 handled below only for GET
            return Math.max(props.getDefaultWeight(), 40);
        }
        if ("GET".equals(m) && p.contains("/asset/transfer") && !p.contains("convert-transfer")) {
            return 1;
        }
        // Binance Spot convert-transfer weight(UID)=5
        if ("POST".equals(m) && p.contains("/asset/convert-transfer") && !p.contains("queryByPage")) {
            return Math.max(props.getDefaultWeight(), 5);
        }
        if ("GET".equals(m) && p.contains("/asset/convert-transfer/queryByPage")) {
            return Math.max(props.getDefaultWeight(), 5);
        }
        // Binance Spot POST get-funding-asset weight = 1
        if ("POST".equals(m)
                && (p.contains("/asset/get-funding-asset") || p.contains("/asset/getFundingAsset"))) {
            return 1;
        }
        // Binance Spot GET /sapi/v1/asset/assetDividend weight = 10
        if ("GET".equals(m) && p.contains("/asset/assetDividend")) {
            return Math.max(props.getDefaultWeight(), 10);
        }
        // Binance Spot GET cloud-mining/queryByPage weight(UID)=600 (LOCAL cap)
        if ("GET".equals(m) && p.contains("/ledger-transfer/cloud-mining/queryByPage")) {
            return Math.max(props.getDefaultWeight(), 40);
        }
        // Binance Spot GET custody/transfer-history weight(IP)=60 (LOCAL cap)
        if ("GET".equals(m) && p.contains("/asset/custody/transfer-history")) {
            return Math.max(props.getDefaultWeight(), 40);
        }
        // Binance Spot sub-account status weight(IP)=10
        if ("GET".equals(m) && p.contains("/sub-account/status")) {
            return Math.max(props.getDefaultWeight(), 10);
        }
        // Binance Spot sub-account assets v3/v4 weight(UID)=60 (LOCAL cap)
        if ("GET".equals(m) && p.contains("/sub-account/assets")) {
            return Math.max(props.getDefaultWeight(), 40);
        }
        // Binance Spot sub-account virtual/list/spotSummary/transfer + deposit sub* weight(IP)=1
        if (p.contains("/sub-account/virtualSubAccount")
                || p.contains("/sub-account/list")
                || p.contains("/sub-account/spotSummary")
                || p.contains("/sub-account/universalTransfer")
                || p.contains("/sub-account/sub/transfer/history")
                || p.contains("/capital/deposit/subAddress")
                || p.contains("/capital/deposit/subHisrec")) {
            return 1;
        }
        // Binance Spot Convert getQuote UID 200 / acceptQuote 500 (LOCAL cap)
        if ("POST".equals(m) && p.contains("/convert/getQuote")) {
            return Math.max(props.getDefaultWeight(), 40);
        }
        if ("POST".equals(m) && p.contains("/convert/acceptQuote")) {
            return Math.max(props.getDefaultWeight(), 40);
        }
        if ("GET".equals(m) && p.contains("/convert/orderStatus")) {
            return Math.max(props.getDefaultWeight(), 5);
        }
        // Binance convert exchangeInfo IP 3000 / assetInfo 100 / tradeFlow UID 3000 (LOCAL cap)
        if ("GET".equals(m) && p.contains("/convert/exchangeInfo")) {
            return Math.max(props.getDefaultWeight(), 40);
        }
        if ("GET".equals(m) && p.contains("/convert/assetInfo")) {
            return Math.max(props.getDefaultWeight(), 20);
        }
        if ("GET".equals(m) && p.contains("/convert/tradeFlow")) {
            return Math.max(props.getDefaultWeight(), 40);
        }
        // Binance Convert limit place UID 500 / cancel 200 / queryOpen 3000 (LOCAL cap)
        if ("POST".equals(m) && p.contains("/convert/limit/placeOrder")) {
            return Math.max(props.getDefaultWeight(), 40);
        }
        if ("POST".equals(m) && p.contains("/convert/limit/cancelOrder")) {
            return Math.max(props.getDefaultWeight(), 40);
        }
        if ("GET".equals(m) && p.contains("/convert/limit/queryOpenOrders")) {
            return Math.max(props.getDefaultWeight(), 40);
        }
        // Binance Spot POST /sapi/v1/asset/dust-btc weight = 1; dust weight = 10 (UID)
        if ("POST".equals(m) && p.contains("/asset/dust-btc")) {
            return 1;
        }
        // Binance Spot POST dust-convert/query weight(IP)=1; convert weight(UID)=10
        if ("POST".equals(m) && p.contains("/asset/dust-convert/query-convertible-assets")) {
            return 1;
        }
        if ("POST".equals(m) && p.contains("/asset/dust-convert/convert")) {
            return Math.max(props.getDefaultWeight(), 10);
        }
        if ("POST".equals(m)
                && p.contains("/asset/dust")
                && !p.contains("/asset/dust-btc")
                && !p.contains("/asset/dust-convert")) {
            return Math.max(props.getDefaultWeight(), 10);
        }
        // Binance Spot GET /sapi/v1/capital/deposit/address/list weight = 10
        if ("GET".equals(m) && p.contains("/capital/deposit/address/list")) {
            return Math.max(props.getDefaultWeight(), 10);
        }
        // Binance Spot GET /sapi/v1/capital/config/getall weight = 10
        if ("GET".equals(m) && (p.contains("/capital/config/getall"))) {
            return Math.max(props.getDefaultWeight(), 10);
        }
        // Binance Spot GET /sapi/v1/accountSnapshot weight = 2400 (LOCAL cap via default* still high — use 40)
        if ("GET".equals(m) && (p.contains("/accountSnapshot"))) {
            return Math.max(props.getDefaultWeight(), 40);
        }
        // Binance Spot POST /sapi/v1/capital/deposit/credit-apply weight(IP)=1
        if ("POST".equals(m) && p.contains("/capital/deposit/credit-apply")) {
            return 1;
        }
        // Binance Spot GET /sapi/v1/capital/deposit/hisrec|address weight = 1|/10
        if ("GET".equals(m) && (p.contains("/capital/deposit/"))) {
            return p.contains("/address") ? Math.max(props.getDefaultWeight(), 10) : 1;
        }
        // Binance Spot GET /sapi/v1/capital/withdraw/quota weight(IP)=10
        if ("GET".equals(m) && p.contains("/capital/withdraw/quota")) {
            return Math.max(props.getDefaultWeight(), 10);
        }
        // Binance Spot convertible-coins weight(UID)=600 (LOCAL cap)
        if (p.contains("/capital/contract/convertible-coins")) {
            return Math.max(props.getDefaultWeight(), 40);
        }
        // Binance Spot GET /sapi/v1/account/info|status weight(IP)=1
        if ("GET".equals(m)
                && (p.contains("/account/info")
                        || p.contains("/sapi/account/info")
                        || p.contains("/account/status")
                        || p.contains("/sapi/account/status"))) {
            return 1;
        }
        // Binance Spot POST enable/disableFastWithdrawSwitch weight(IP)=1
        if ("POST".equals(m)
                && (p.contains("enableFastWithdrawSwitch") || p.contains("disableFastWithdrawSwitch"))) {
            return 1;
        }
        // Binance Spot POST /sapi/v1/capital/withdraw/cancel weight(UID)=900 (LOCAL cap)
        if ("POST".equals(m) && p.contains("/capital/withdraw/cancel")) {
            return Math.max(props.getDefaultWeight(), 40);
        }
        // Binance Spot GET /sapi/v1/asset/wallet/balance weight(IP)=60 (LOCAL cap)
        if ("GET".equals(m) && p.contains("/asset/wallet/balance")) {
            return Math.max(props.getDefaultWeight(), 40);
        }
        // Binance Spot GET /sapi/v1/spot/delist-schedule weight(IP)=100 (LOCAL cap)
        if ("GET".equals(m) && p.contains("/spot/delist-schedule")) {
            return Math.max(props.getDefaultWeight(), 40);
        }
        // Binance Spot GET /sapi/v1/spot/open-symbol-list weight(IP)=100 (LOCAL cap)
        if ("GET".equals(m) && p.contains("/spot/open-symbol-list")) {
            return Math.max(props.getDefaultWeight(), 40);
        }
        // Binance Spot GET /sapi/v1/spot/asset/tags weight(IP)=100 (LOCAL cap)
        if ("GET".equals(m) && p.contains("/spot/asset/tags")) {
            return Math.max(props.getDefaultWeight(), 40);
        }
        // Binance Spot GET /sapi/v1/capital/withdraw/history|address/list weight (LOCAL)
        if ("GET".equals(m) && p.contains("/capital/withdraw/address/list")) {
            return Math.max(props.getDefaultWeight(), 10);
        }
        // Binance Spot POST /sapi/v1/capital/withdraw/apply weight(UID)=900 (LOCAL cap)
        if ("POST".equals(m) && p.contains("/capital/withdraw/apply")) {
            return Math.max(props.getDefaultWeight(), 40);
        }
        if ("GET".equals(m) && (p.contains("/capital/withdraw/"))) {
            return 1;
        }
        // Binance Spot POST /api/v3/sor/order weight = 1
        if ("POST".equals(m) && (p.equals("/api/v1/sor/order") || p.equals("/api/v1/sor/orders")
                || p.startsWith("/api/v1/sor/order?") || p.startsWith("/api/v1/sor/orders?"))) {
            return 1;
        }
        // Binance Spot GET /api/v3/myAllocations weight = 20
        if ("GET".equals(m) && (p.equals("/api/v1/myAllocations") || p.startsWith("/api/v1/myAllocations?")
                || p.equals("/api/v1/allocations") || p.startsWith("/api/v1/allocations?"))) {
            return Math.max(props.getDefaultWeight(), 20);
        }
        // Binance Spot GET /api/v3/rateLimit/order weight = 40
        if ("GET".equals(m) && (p.equals("/api/v1/rateLimit/order") || p.startsWith("/api/v1/rateLimit/order?"))) {
            return Math.max(props.getDefaultWeight(), 40);
        }
        if ("GET".equals(m) && (p.equals("/api/v1/allOrderList") || p.startsWith("/api/v1/allOrderList?")
                || p.equals("/api/v1/allOrderLists") || p.startsWith("/api/v1/allOrderLists?"))) {
            return Math.max(props.getDefaultWeight(), 20);
        }
        if ("GET".equals(m) && (p.equals("/api/v1/openOrderList") || p.startsWith("/api/v1/openOrderList?")
                || p.equals("/api/v1/openOrderLists") || p.startsWith("/api/v1/openOrderLists?"))) {
            return Math.max(props.getDefaultWeight(), 6);
        }
        if ("GET".equals(m) && (p.equals("/api/v1/orderList") || p.startsWith("/api/v1/orderList?")
                || p.equals("/api/v1/orderLists") || p.startsWith("/api/v1/orderLists?"))) {
            return Math.max(props.getDefaultWeight(), 4);
        }
        if (("POST".equals(m) || "DELETE".equals(m))
                && (p.startsWith("/api/v1/order") || p.startsWith("/api/v1/orders"))) {
            return props.getOrderWeight();
        }
        return props.getDefaultWeight();
    }

    /** Test helper / ops: drop idle buckets (best-effort). */
    void purgeIdle(long olderThanMs) {
        long cutoff = System.currentTimeMillis() - olderThanMs;
        Iterator<ConcurrentHashMap.Entry<String, Deque<long[]>>> it = windows.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            Deque<long[]> q = e.getValue();
            synchronized (q) {
                while (!q.isEmpty() && q.peekFirst()[0] < cutoff) {
                    q.removeFirst();
                }
                if (q.isEmpty()) {
                    it.remove();
                }
            }
        }
    }
}
