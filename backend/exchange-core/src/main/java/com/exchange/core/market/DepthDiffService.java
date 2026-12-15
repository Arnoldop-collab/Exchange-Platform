package com.exchange.core.market;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Builds Binance Spot–style incremental depthUpdate payloads by diffing successive book snapshots.
 * LOCAL: absolute top-N snapshot comparison (not per-order journal replay).
 */
@Component
public class DepthDiffService {

    public record BookSnapshot(long lastUpdateId, Map<String, String> bids, Map<String, String> asks) {}

    private final ConcurrentHashMap<String, BookSnapshot> last = new ConcurrentHashMap<>();

    /** Diff current REST-style depth map against previous; update cache; return depthUpdate event. */
    @SuppressWarnings("unchecked")
    public Map<String, Object> nextUpdate(String symbol, Map<String, Object> depthSnapshot) {
        String sym = symbol.toUpperCase();
        long updateId = toLong(depthSnapshot.get("lastUpdateId"));
        Map<String, String> bids = levelsToMap(depthSnapshot.get("bids"));
        Map<String, String> asks = levelsToMap(depthSnapshot.get("asks"));
        BookSnapshot current = new BookSnapshot(updateId, bids, asks);

        BookSnapshot prev = last.put(sym, current);
        long firstUpdateId = prev == null ? updateId : prev.lastUpdateId() + 1;
        if (prev != null && updateId <= prev.lastUpdateId()) {
            // Stale / equal — still emit empty delta with current ids for keepalive semantics.
            firstUpdateId = updateId;
        }

        List<List<String>> b = prev == null ? toAbsoluteLevels(bids) : diffSide(prev.bids(), bids);
        List<List<String>> a = prev == null ? toAbsoluteLevels(asks) : diffSide(prev.asks(), asks);

        Map<String, Object> evt = new LinkedHashMap<>();
        evt.put("e", "depthUpdate");
        evt.put("E", System.currentTimeMillis());
        evt.put("s", sym);
        evt.put("U", firstUpdateId);
        evt.put("u", updateId);
        evt.put("b", b);
        evt.put("a", a);
        evt.put("source", "LOCAL");
        return evt;
    }

    /** Apply a depthUpdate onto a local absolute book (for tests / clients). */
    public static Map<String, Object> applyUpdate(Map<String, Object> book, Map<String, Object> update) {
        Map<String, String> bids = levelsToMap(book.get("bids"));
        Map<String, String> asks = levelsToMap(book.get("asks"));
        applySide(bids, update.get("b"));
        applySide(asks, update.get("a"));
        Map<String, Object> out = new HashMap<>(book);
        out.put("lastUpdateId", update.get("u"));
        out.put("bids", toSortedBidLevels(bids));
        out.put("asks", toSortedAskLevels(asks));
        return out;
    }

    static List<List<String>> diffSide(Map<String, String> before, Map<String, String> after) {
        List<List<String>> deltas = new ArrayList<>();
        for (Map.Entry<String, String> e : after.entrySet()) {
            String prevQty = before.get(e.getKey());
            if (prevQty == null || new BigDecimal(prevQty).compareTo(new BigDecimal(e.getValue())) != 0) {
                deltas.add(List.of(e.getKey(), e.getValue()));
            }
        }
        for (String price : before.keySet()) {
            if (!after.containsKey(price)) {
                deltas.add(List.of(price, "0"));
            }
        }
        return deltas;
    }

    @SuppressWarnings("unchecked")
    private static void applySide(Map<String, String> side, Object levelsObj) {
        if (!(levelsObj instanceof List<?> levels)) {
            return;
        }
        for (Object row : levels) {
            if (!(row instanceof List<?> lvl) || lvl.size() < 2) {
                continue;
            }
            String px = String.valueOf(lvl.get(0));
            String qty = String.valueOf(lvl.get(1));
            if (new BigDecimal(qty).signum() == 0) {
                side.remove(px);
            } else {
                side.put(normalizePrice(px), normalizeQty(qty));
            }
        }
    }

    @SuppressWarnings("unchecked")
    static Map<String, String> levelsToMap(Object levelsObj) {
        Map<String, String> map = new LinkedHashMap<>();
        if (!(levelsObj instanceof List<?> levels)) {
            return map;
        }
        for (Object row : levels) {
            if (!(row instanceof List<?> lvl) || lvl.size() < 2) {
                continue;
            }
            String px = normalizePrice(String.valueOf(lvl.get(0)));
            String qty = normalizeQty(String.valueOf(lvl.get(1)));
            if (new BigDecimal(qty).signum() > 0) {
                map.put(px, qty);
            }
        }
        return map;
    }

    private static List<List<String>> toAbsoluteLevels(Map<String, String> side) {
        List<List<String>> out = new ArrayList<>();
        for (Map.Entry<String, String> e : side.entrySet()) {
            out.add(List.of(e.getKey(), e.getValue()));
        }
        return out;
    }

    private static List<List<String>> toSortedBidLevels(Map<String, String> bids) {
        return bids.entrySet().stream()
                .sorted((x, y) -> new BigDecimal(y.getKey()).compareTo(new BigDecimal(x.getKey())))
                .map(e -> List.of(e.getKey(), e.getValue()))
                .toList();
    }

    private static List<List<String>> toSortedAskLevels(Map<String, String> asks) {
        return asks.entrySet().stream()
                .sorted((x, y) -> new BigDecimal(x.getKey()).compareTo(new BigDecimal(y.getKey())))
                .map(e -> List.of(e.getKey(), e.getValue()))
                .toList();
    }

    private static String normalizePrice(String px) {
        return new BigDecimal(px).stripTrailingZeros().toPlainString();
    }

    private static String normalizeQty(String qty) {
        return new BigDecimal(qty).stripTrailingZeros().toPlainString();
    }

    private static long toLong(Object v) {
        if (v == null) {
            return 0L;
        }
        if (v instanceof Number n) {
            return n.longValue();
        }
        return Long.parseLong(String.valueOf(v));
    }
}
