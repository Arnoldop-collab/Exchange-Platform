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

class CustodyTransferServiceTest {

    @Test
    void historyRequiresEmail() {
        CustodyTransferService svc =
                new CustodyTransferService(mock(JdbcTemplate.class), mock(LedgerService.class));
        assertThrows(
                BusinessException.class,
                () -> svc.transferHistory(UUID.randomUUID(), " ", 1L, 2L, null, null, 1, 10));
    }

    @Test
    void historyRejectsOver90Days() {
        CustodyTransferService svc =
                new CustodyTransferService(mock(JdbcTemplate.class), mock(LedgerService.class));
        long start = 1L;
        long end = start + 91L * 24 * 60 * 60 * 1000;
        assertThrows(
                BusinessException.class,
                () -> svc.transferHistory(
                        UUID.randomUUID(), "a@test.local", start, end, null, null, 1, 10));
    }

    @Test
    void applyRejectsInvalidType() {
        CustodyTransferService svc =
                new CustodyTransferService(mock(JdbcTemplate.class), mock(LedgerService.class));
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> svc.apply(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "a@test.local",
                        "Transfer",
                        "USDT",
                        new BigDecimal("1"),
                        "cid-1"));
        assertEquals("INVALID_TYPE", ex.getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    void historyMapsRows() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), any(), any(), any(), any()))
                .thenReturn(1);
        when(jdbc.query(anyString(), any(RowMapper.class), any(), any(), any(), any(), any(), any()))
                .thenAnswer(inv -> {
                    RowMapper<Map<String, Object>> rm = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getString("client_tran_id")).thenReturn("c1");
                    when(rs.getString("transfer_type")).thenReturn("Delegate");
                    when(rs.getString("asset_code")).thenReturn("USDT");
                    when(rs.getBigDecimal("amount")).thenReturn(new BigDecimal("2"));
                    when(rs.getLong("create_time_ms")).thenReturn(1000L);
                    return List.of(rm.mapRow(rs, 0));
                });
        CustodyTransferService svc = new CustodyTransferService(jdbc, mock(LedgerService.class));
        Map<String, Object> out = svc.transferHistory(
                UUID.randomUUID(), "A@Test.Local", 1L, 2L, null, null, 1, 10);
        assertEquals(1, out.get("total"));
        List<Map<String, Object>> rows = (List<Map<String, Object>>) out.get("rows");
        assertEquals(1, rows.size());
        assertEquals("Delegate", rows.get(0).get("transferType"));
        assertEquals("USDT", rows.get(0).get("asset"));
        assertTrue(rows.get(0).containsKey("clientTranId"));
    }
}
