package com.exchange.core.market;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds Binance Spot–style aggregate trades by merging consecutive tape prints that share
 * the same price and buyer-maker flag (LOCAL approximation of exchange matching aggregation).
 */
public final class AggTrades {

    private AggTrades() {}

    public record TapePrint(
            long id, BigDecimal price, BigDecimal qty, long timeMillis, boolean buyerMaker) {}

    /**
     * @param prints chronological ascending order (oldest first)
     * @return ascending aggregate rows with Binance field names {@code a,p,q,f,l,T,m}
     */
    public static List<Map<String, Object>> aggregate(List<TapePrint> prints) {
        if (prints == null || prints.isEmpty()) {
            return List.of();
        }
        List<Map<String, Object>> out = new ArrayList<>();
        TapePrint first = prints.getFirst();
        long aggId = first.id();
        long f = first.id();
        long l = first.id();
        BigDecimal price = first.price();
        BigDecimal qty = first.qty();
        long time = first.timeMillis();
        boolean maker = first.buyerMaker();

        for (int i = 1; i < prints.size(); i++) {
            TapePrint cur = prints.get(i);
            boolean same =
                    price.compareTo(cur.price()) == 0 && maker == cur.buyerMaker();
            if (same) {
                qty = qty.add(cur.qty());
                l = cur.id();
                time = cur.timeMillis();
            } else {
                out.add(row(aggId, price, qty, f, l, time, maker));
                aggId = cur.id();
                f = cur.id();
                l = cur.id();
                price = cur.price();
                qty = cur.qty();
                time = cur.timeMillis();
                maker = cur.buyerMaker();
            }
        }
        out.add(row(aggId, price, qty, f, l, time, maker));
        return Collections.unmodifiableList(out);
    }

    private static Map<String, Object> row(
            long a, BigDecimal p, BigDecimal q, long f, long l, long t, boolean m) {
        Map<String, Object> row = new HashMap<>();
        row.put("a", a);
        row.put("p", p.stripTrailingZeros().toPlainString());
        row.put("q", q.stripTrailingZeros().toPlainString());
        row.put("f", f);
        row.put("l", l);
        row.put("T", t);
        row.put("m", m);
        return row;
    }
}
