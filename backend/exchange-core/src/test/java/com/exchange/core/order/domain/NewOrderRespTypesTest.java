package com.exchange.core.order.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.exchange.core.clearing.TradeView;
import com.exchange.core.common.api.BusinessException;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NewOrderRespTypesTest {

    @Test
    void defaultsLimitMarketToFullOthersAck() {
        assertEquals("FULL", NewOrderRespTypes.resolve(null, "LIMIT"));
        assertEquals("FULL", NewOrderRespTypes.resolve(null, "MARKET"));
        assertEquals("ACK", NewOrderRespTypes.resolve(null, "STOP_LOSS_LIMIT"));
        assertEquals("ACK", NewOrderRespTypes.resolve(null, "LIMIT_MAKER"));
        assertEquals("RESULT", NewOrderRespTypes.resolve("RESULT", "LIMIT"));
    }

    @Test
    void rejectsBadType() {
        assertThrows(BusinessException.class, () -> NewOrderRespTypes.resolve("FAST", "LIMIT"));
    }

    @Test
    void ackOmitsFillsAndQty() {
        Map<String, Object> m = NewOrderRespTypes.project(sample("LIMIT"), "ACK", List.of());
        assertEquals("BTCUSDT", m.get("symbol"));
        assertFalse(m.containsKey("fills"));
        assertFalse(m.containsKey("origQty"));
        assertTrue(m.containsKey("transactTime"));
    }

    @Test
    void resultIncludesSorFieldsWhenUsed() {
        OrderView sor = new OrderView(
                1L,
                "cli-sor",
                UUID.randomUUID(),
                "BTCUSDT",
                "BUY",
                "LIMIT",
                "GTC",
                new BigDecimal("50000"),
                null,
                null,
                null,
                null,
                new BigDecimal("0.01"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                "NEW",
                null,
                "LOCAL",
                null,
                OffsetDateTime.parse("2026-12-16T12:00:00Z"),
                OffsetDateTime.parse("2026-12-16T12:00:00Z"),
                true,
                "EXCHANGE");
        Map<String, Object> m = NewOrderRespTypes.project(sor, "RESULT", List.of());
        assertEquals(true, m.get("usedSor"));
        assertEquals("EXCHANGE", m.get("workingFloor"));
        Map<String, Object> plain = NewOrderRespTypes.project(sample("LIMIT"), "RESULT", List.of());
        assertFalse(plain.containsKey("usedSor"));
        assertFalse(plain.containsKey("workingFloor"));
    }

    @Test
    void fullIncludesFills() {
        TradeView fill = new TradeView(
                "BTCUSDT",
                9L,
                "t-9",
                1L,
                -1L,
                new BigDecimal("50000"),
                new BigDecimal("0.01"),
                new BigDecimal("500"),
                new BigDecimal("0.5"),
                "USDT",
                1L,
                true,
                false,
                true);
        Map<String, Object> m = NewOrderRespTypes.project(sample("LIMIT"), "FULL", List.of(fill));
        assertTrue(m.containsKey("origQty"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> fills = (List<Map<String, Object>>) m.get("fills");
        assertEquals(1, fills.size());
        assertEquals("50000", fills.getFirst().get("price"));
        assertEquals(9L, fills.getFirst().get("tradeId"));
    }

    private static OrderView sample(String type) {
        OffsetDateTime now = OffsetDateTime.parse("2026-12-16T12:00:00Z");
        return new OrderView(
                1L,
                "cli-1",
                UUID.randomUUID(),
                "BTCUSDT",
                "BUY",
                type,
                "GTC",
                new BigDecimal("50000"),
                null,
                null,
                null,
                null,
                new BigDecimal("0.01"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                "NEW",
                null,
                "LOCAL",
                null,
                now,
                now, false, null);
    }
}
