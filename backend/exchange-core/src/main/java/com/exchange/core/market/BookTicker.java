package com.exchange.core.market;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Binance Spot–style best bid/ask bookTicker payload builders.
 */
public final class BookTicker {

    private BookTicker() {}

    /** REST shape: symbol, bidPrice, bidQty, askPrice, askQty (+ LOCAL source / updateId). */
    public static Map<String, Object> fromBook(String symbol, Map<String, Object> book) {
        String sym = symbol.toUpperCase();
        Level bid = top(book.get("bids"));
        Level ask = top(book.get("asks"));
        Map<String, Object> out = new HashMap<>();
        out.put("symbol", sym);
        out.put("bidPrice", bid == null ? null : bid.price);
        out.put("bidQty", bid == null ? null : bid.qty);
        out.put("askPrice", ask == null ? null : ask.price);
        out.put("askQty", ask == null ? null : ask.qty);
        out.put("lastUpdateId", book.get("lastUpdateId"));
        out.put("source", "LOCAL");
        return out;
    }

    /** WS event shape: e/u/s/b/B/a/A. */
    public static Map<String, Object> toWsEvent(Map<String, Object> rest) {
        Map<String, Object> evt = new HashMap<>();
        evt.put("e", "bookTicker");
        evt.put("u", rest.get("lastUpdateId"));
        evt.put("s", rest.get("symbol"));
        evt.put("b", plain(rest.get("bidPrice")));
        evt.put("B", plain(rest.get("bidQty")));
        evt.put("a", plain(rest.get("askPrice")));
        evt.put("A", plain(rest.get("askQty")));
        return evt;
    }

    private static Level top(Object levelsObj) {
        if (!(levelsObj instanceof List<?> levels) || levels.isEmpty()) {
            return null;
        }
        Object first = levels.getFirst();
        if (!(first instanceof List<?> lvl) || lvl.size() < 2) {
            return null;
        }
        return new Level(String.valueOf(lvl.get(0)), String.valueOf(lvl.get(1)));
    }

    private static String plain(Object v) {
        if (v == null) {
            return null;
        }
        if (v instanceof BigDecimal bd) {
            return bd.stripTrailingZeros().toPlainString();
        }
        return String.valueOf(v);
    }

    private record Level(String price, String qty) {}
}
