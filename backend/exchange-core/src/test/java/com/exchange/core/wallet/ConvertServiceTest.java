package com.exchange.core.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.service.LedgerService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;

class ConvertServiceTest {

    @Test
    void parseValidTimeDefaultsTo10s() {
        assertEquals(10_000L, ConvertService.parseValidTimeMs(null));
        assertEquals(10_000L, ConvertService.parseValidTimeMs("10s"));
        assertEquals(30_000L, ConvertService.parseValidTimeMs("30s"));
        assertEquals(60_000L, ConvertService.parseValidTimeMs("1m"));
        assertEquals(120_000L, ConvertService.parseValidTimeMs("2m"));
    }

    @Test
    void parseValidTimeRejectsUnknown() {
        assertThrows(BusinessException.class, () -> ConvertService.parseValidTimeMs("5m"));
    }

    @Test
    void parseExpiredTypeDays() {
        assertEquals(24L * 60 * 60 * 1000, ConvertService.parseExpiredTypeMs("1_D"));
        assertEquals(3L * 24 * 60 * 60 * 1000, ConvertService.parseExpiredTypeMs("3_D"));
        assertEquals(24L * 60 * 60 * 1000, ConvertService.parseExpiredTypeMs(null));
        assertThrows(BusinessException.class, () -> ConvertService.parseExpiredTypeMs("2_D"));
    }

    @Test
    void placeLimitOrderRejectsInvalidSide() {
        ConvertService svc = new ConvertService(mock(JdbcTemplate.class), mock(LedgerService.class));
        assertThrows(
                BusinessException.class,
                () -> svc.placeLimitOrder(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "BTC",
                        "USDT",
                        new BigDecimal("65000"),
                        "HOLD",
                        "1_D",
                        new BigDecimal("0.01"),
                        null,
                        "SPOT"));
    }

    @Test
    void getQuoteRequiresAssets() {
        ConvertService svc = new ConvertService(mock(JdbcTemplate.class), mock(LedgerService.class));
        assertThrows(
                BusinessException.class,
                () -> svc.getQuote(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        null,
                        "USDT",
                        BigDecimal.ONE,
                        null,
                        null,
                        null));
    }

    @Test
    void minMaxAmounts() {
        assertEquals(new BigDecimal("1"), ConvertService.minAmount("USDT"));
        assertEquals(new BigDecimal("50"), ConvertService.maxAmount("BTC"));
    }

    @Test
    void tradeFlowRejectsWindowOver30Days() {
        ConvertService svc = new ConvertService(mock(JdbcTemplate.class), mock(LedgerService.class));
        long start = 1L;
        long end = start + 31L * 24 * 60 * 60 * 1000;
        assertThrows(
                BusinessException.class,
                () -> svc.tradeFlow(UUID.randomUUID(), start, end, 100));
    }

    @Test
    @SuppressWarnings("unchecked")
    void exchangeInfoBuildsPairs() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(RowMapper.class))).thenReturn(List.of("USDT", "ETH"));
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("BTC"))).thenReturn(8);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("BNB"))).thenReturn(8);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("USDT"))).thenReturn(8);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("ETH"))).thenReturn(8);
        ConvertService svc = new ConvertService(jdbc, mock(LedgerService.class));
        List<Map<String, Object>> pairs = svc.exchangeInfo("USDT", "BNB");
        assertEquals(1, pairs.size());
        assertEquals("USDT", pairs.get(0).get("fromAsset"));
        assertEquals("BNB", pairs.get(0).get("toAsset"));
        assertTrue(pairs.get(0).containsKey("fromAssetMinAmount"));
    }
}
