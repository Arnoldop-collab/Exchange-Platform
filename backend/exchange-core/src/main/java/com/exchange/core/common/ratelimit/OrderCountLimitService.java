package com.exchange.core.common.ratelimit;

import com.exchange.core.common.api.BusinessException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Binance Spot–style unfilled order count (LOCAL, in-memory).
 *
 * <p>Successful place increments; first fill decrements; cancel/expire does not.
 * Not multi-instance — Redis needed for HA.
 */
@Service
public class OrderCountLimitService {

    public static final String HDR_10S = "X-MBX-ORDER-COUNT-10S";
    public static final String HDR_1D = "X-MBX-ORDER-COUNT-1D";

    /** LOCAL defaults (lower than production Binance for testability). */
    public static final int LIMIT_10S = 50;

    public static final int LIMIT_1D = 160_000;

    private static final long WINDOW_10S_MS = 10_000L;
    private static final long WINDOW_1D_MS = 86_400_000L;

    private record PlaceEvent(long placedAtMs, long orderId, boolean firstFilled) {}

    private final ConcurrentHashMap<UUID, List<PlaceEvent>> byAccount = new ConcurrentHashMap<>();

    public void assertCanPlace(UUID accountId) {
        Counts c = snapshot(accountId, System.currentTimeMillis());
        if (c.count10s() >= LIMIT_10S || c.count1d() >= LIMIT_1D) {
            throw new BusinessException(
                    "TOO_MANY_ORDERS",
                    "Too many new orders; unfilled order rate limit exceeded",
                    HttpStatus.TOO_MANY_REQUESTS);
        }
    }

    public void onOrderPlaced(UUID accountId, long orderId) {
        long now = System.currentTimeMillis();
        List<PlaceEvent> list = byAccount.computeIfAbsent(accountId, k -> new ArrayList<>());
        synchronized (list) {
            prune(list, now);
            list.add(new PlaceEvent(now, orderId, false));
        }
    }

    /** Decrement when an order receives its first fill (partial or full). */
    public void onOrderFirstFill(UUID accountId, long orderId) {
        List<PlaceEvent> list = byAccount.get(accountId);
        if (list == null) {
            return;
        }
        synchronized (list) {
            for (int i = 0; i < list.size(); i++) {
                PlaceEvent e = list.get(i);
                if (e.orderId() == orderId && !e.firstFilled()) {
                    list.set(i, new PlaceEvent(e.placedAtMs(), e.orderId(), true));
                    return;
                }
            }
        }
    }

    public Counts snapshot(UUID accountId) {
        return snapshot(accountId, System.currentTimeMillis());
    }

    public List<Map<String, Object>> usage(UUID accountId) {
        Counts c = snapshot(accountId);
        List<Map<String, Object>> out = new ArrayList<>(2);
        out.add(row("SECOND", 10, LIMIT_10S, c.count10s()));
        out.add(row("DAY", 1, LIMIT_1D, c.count1d()));
        return out;
    }

    public record Counts(int count10s, int count1d) {}

    private Counts snapshot(UUID accountId, long now) {
        List<PlaceEvent> list = byAccount.get(accountId);
        if (list == null) {
            return new Counts(0, 0);
        }
        synchronized (list) {
            prune(list, now);
            int c10 = 0;
            int cDay = 0;
            for (PlaceEvent e : list) {
                if (e.firstFilled()) {
                    continue;
                }
                if (e.placedAtMs() > now - WINDOW_10S_MS) {
                    c10++;
                }
                if (e.placedAtMs() > now - WINDOW_1D_MS) {
                    cDay++;
                }
            }
            return new Counts(c10, cDay);
        }
    }

    private static void prune(List<PlaceEvent> list, long now) {
        Iterator<PlaceEvent> it = list.iterator();
        while (it.hasNext()) {
            PlaceEvent e = it.next();
            if (e.placedAtMs() <= now - WINDOW_1D_MS) {
                it.remove();
            }
        }
    }

    private static Map<String, Object> row(String interval, int intervalNum, int limit, int count) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("rateLimitType", "ORDERS");
        m.put("interval", interval);
        m.put("intervalNum", intervalNum);
        m.put("limit", limit);
        m.put("count", count);
        return m;
    }
}
