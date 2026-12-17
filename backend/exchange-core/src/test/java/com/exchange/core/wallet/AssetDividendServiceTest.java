package com.exchange.core.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.LedgerModels.LedgerTxResult;
import com.exchange.core.ledger.service.LedgerService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;

class AssetDividendServiceTest {

    @Test
    void listRejectsWindowOver180Days() {
        AssetDividendService svc =
                new AssetDividendService(mock(JdbcTemplate.class), mock(LedgerService.class));
        long start = 1L;
        long end = start + 181L * 24 * 60 * 60 * 1000;
        assertThrows(
                BusinessException.class,
                () -> svc.list(UUID.randomUUID(), null, start, end, 20));
    }

    @Test
    void applyRejectsInvalidDirection() {
        AssetDividendService svc =
                new AssetDividendService(mock(JdbcTemplate.class), mock(LedgerService.class));
        assertThrows(
                BusinessException.class,
                () -> svc.apply(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "USDT",
                        new BigDecimal("1"),
                        0,
                        "x",
                        "k"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void applyCreditsAndReturnsId() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        UUID userId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        UUID txId = UUID.randomUUID();

        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("div:" + accountId + ":idem-d")))
                .thenReturn(null);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("USDT"))).thenReturn(8);
        when(ledger.applyDividend(
                        eq(accountId), eq("USDT"), eq(new BigDecimal("2")), eq(1), eq("div:" + accountId + ":idem-d")))
                .thenReturn(new LedgerTxResult(txId, "div:" + accountId + ":idem-d", false));
        when(jdbc.query(
                        anyString(),
                        any(ResultSetExtractor.class),
                        any(),
                        any(),
                        any(),
                        any(),
                        anyInt(),
                        any(),
                        any(),
                        any(),
                        any()))
                .thenReturn(99L);

        AssetDividendService svc = new AssetDividendService(jdbc, ledger);
        Map<String, Object> out = svc.apply(
                userId, accountId, "USDT", new BigDecimal("2"), 1, "LOCAL distribution", "idem-d");
        assertEquals(99L, out.get("id"));
        assertEquals(1, out.get("direction"));
        assertEquals(false, out.get("reused"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void listMapsRows() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        UUID accountId = UUID.randomUUID();
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenAnswer(inv -> {
            RowMapper<Map<String, Object>> rm = inv.getArgument(1);
            java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
            when(rs.getLong("id")).thenReturn(7L);
            when(rs.getBigDecimal("amount")).thenReturn(new BigDecimal("10"));
            when(rs.getString("asset_code")).thenReturn("BNB");
            when(rs.getLong("div_time_ms")).thenReturn(1000L);
            when(rs.getString("en_info")).thenReturn("BNB distribution");
            when(rs.getShort("direction")).thenReturn((short) 1);
            return List.of(rm.mapRow(rs, 0));
        });
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), any(Object[].class))).thenReturn(1);

        AssetDividendService svc = new AssetDividendService(jdbc, ledger);
        Map<String, Object> out = svc.list(accountId, "BNB", 1L, 2000L, 20);
        assertEquals(1, out.get("total"));
        List<Map<String, Object>> rows = (List<Map<String, Object>>) out.get("rows");
        assertEquals("BNB", rows.get(0).get("asset"));
        assertEquals(1, rows.get(0).get("direction"));
    }
}
