package com.exchange.core.market;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AvgPriceTest {

    @Test
    void volumeWeightedAverage() {
        List<AvgPrice.TradePrint> trades = List.of(
                new AvgPrice.TradePrint(new BigDecimal("100"), new BigDecimal("1"), 1L),
                new AvgPrice.TradePrint(new BigDecimal("200"), new BigDecimal("3"), 2L));
        Map<String, Object> out = AvgPrice.fromTrades(5, trades, 2L);
        assertEquals(5, out.get("mins"));
        assertEquals(2L, out.get("closeTime"));
        // (100*1 + 200*3) / 4 = 175
        assertEquals("175", out.get("price"));
    }

    @Test
    void emptyWindowYieldsNullPrice() {
        Map<String, Object> out = AvgPrice.fromTrades(5, List.of(), 99L);
        assertNull(out.get("price"));
        assertEquals(99L, out.get("closeTime"));
    }
}
