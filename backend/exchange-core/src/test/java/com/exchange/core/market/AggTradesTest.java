package com.exchange.core.market;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AggTradesTest {

    @Test
    void mergesConsecutiveSamePriceAndSide() {
        List<Map<String, Object>> rows =
                AggTrades.aggregate(
                        List.of(
                                print(1, "100", "1", 10, true),
                                print(2, "100", "2", 11, true),
                                print(3, "101", "1", 12, true),
                                print(4, "101", "1", 13, false)));
        assertEquals(3, rows.size());
        assertEquals(1L, rows.get(0).get("a"));
        assertEquals("3", rows.get(0).get("q"));
        assertEquals(1L, rows.get(0).get("f"));
        assertEquals(2L, rows.get(0).get("l"));
        assertEquals(3L, rows.get(1).get("a"));
        assertEquals(4L, rows.get(2).get("a"));
        assertEquals(false, rows.get(2).get("m"));
    }

    @Test
    void emptyInput() {
        assertEquals(List.of(), AggTrades.aggregate(List.of()));
    }

    private static AggTrades.TapePrint print(
            long id, String price, String qty, long time, boolean maker) {
        return new AggTrades.TapePrint(id, new BigDecimal(price), new BigDecimal(qty), time, maker);
    }
}
