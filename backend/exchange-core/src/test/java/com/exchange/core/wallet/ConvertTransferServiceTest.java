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
import java.sql.ResultSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;

class ConvertTransferServiceTest {

    @Test
    void rejectsShortClientTranId() {
        ConvertTransferService svc = new ConvertTransferService(
                mock(JdbcTemplate.class), mock(LedgerService.class), mock(AssetTransferService.class));
        assertThrows(
                BusinessException.class,
                () -> svc.convertTransfer(
                        UUID.randomUUID(), "short", "USDT", new BigDecimal("1"), "USDC", "MAIN"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void rejectsNonStablePair() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), any(), any())).thenReturn(null);
        ConvertTransferService svc = new ConvertTransferService(
                jdbc, mock(LedgerService.class), mock(AssetTransferService.class));
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> svc.convertTransfer(
                        UUID.randomUUID(),
                        "client-tran-id-20chars",
                        "USDT",
                        new BigDecimal("1"),
                        "BTC",
                        "MAIN"));
        assertEquals("PAIR_UNSUPPORTED", ex.getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    void reusesExistingClientTranId() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID userId = UUID.randomUUID();
        String client = "m125-client-tran-id-xx";
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(userId), eq(client)))
                .thenAnswer(inv -> {
                    Map<String, Object> m = new java.util.LinkedHashMap<>();
                    m.put("tranId", 9L);
                    m.put("status", "S");
                    return m;
                });
        ConvertTransferService svc = new ConvertTransferService(
                jdbc, mock(LedgerService.class), mock(AssetTransferService.class));
        Map<String, Object> out =
                svc.convertTransfer(userId, client, "USDT", new BigDecimal("1"), "USDC", "MAIN");
        assertEquals(9L, out.get("tranId"));
        assertEquals("S", out.get("status"));
        assertEquals(true, out.get("reused"));
    }

    @Test
    void queryByPageRejectsOver90Days() {
        ConvertTransferService svc = new ConvertTransferService(
                mock(JdbcTemplate.class), mock(LedgerService.class), mock(AssetTransferService.class));
        long start = 1L;
        long end = start + 91L * 24 * 60 * 60 * 1000;
        assertThrows(
                BusinessException.class,
                () -> svc.queryByPage(UUID.randomUUID(), null, null, start, end, null, 1, 10));
    }

    @Test
    @SuppressWarnings("unchecked")
    void queryByPageMapsRows() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), any(), any(), any())).thenReturn(1);
        when(jdbc.query(anyString(), any(RowMapper.class), any(), any(), any(), any(), any()))
                .thenAnswer(inv -> {
                    RowMapper<Map<String, Object>> rm = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getLong("id")).thenReturn(7L);
                    when(rs.getInt("transfer_type")).thenReturn(244);
                    when(rs.getLong("create_time_ms")).thenReturn(1000L);
                    when(rs.getString("deducted_asset")).thenReturn("USDT");
                    when(rs.getBigDecimal("deducted_amount")).thenReturn(new BigDecimal("10"));
                    when(rs.getString("target_asset")).thenReturn("USDC");
                    when(rs.getBigDecimal("target_amount")).thenReturn(new BigDecimal("10"));
                    when(rs.getString("status")).thenReturn("S");
                    when(rs.getString("account_type")).thenReturn("MAIN");
                    return List.of(rm.mapRow(rs, 0));
                });

        ConvertTransferService svc = new ConvertTransferService(
                jdbc, mock(LedgerService.class), mock(AssetTransferService.class));
        Map<String, Object> out = svc.queryByPage(UUID.randomUUID(), null, null, 1L, 2L, null, 1, 10);
        assertEquals(1, out.get("total"));
        List<Map<String, Object>> rows = (List<Map<String, Object>>) out.get("rows");
        assertEquals(1, rows.size());
        assertEquals(7L, rows.get(0).get("tranId"));
        assertEquals(244, rows.get(0).get("type"));
        assertEquals("USDC", rows.get(0).get("targetAsset"));
        assertTrue(rows.get(0).containsKey("deductedAmount"));
    }
}
