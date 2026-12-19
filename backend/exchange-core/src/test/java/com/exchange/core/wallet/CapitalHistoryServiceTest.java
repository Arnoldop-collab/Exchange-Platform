package com.exchange.core.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.exchange.core.common.api.BusinessException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class CapitalHistoryServiceTest {

    @Test
    void rejectsRangeOver90Days() {
        CapitalHistoryService svc =
                new CapitalHistoryService(mock(JdbcTemplate.class), mock(CapitalConfigService.class));
        long end = System.currentTimeMillis();
        long start = end - (91L * 24 * 60 * 60 * 1000);
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> svc.depositHistory(UUID.randomUUID(), null, null, start, end, 0, 100));
        assertEquals("INVALID_TIME_RANGE", ex.getCode());
    }

    @Test
    void pendingDepositStatusQueriesArrivals() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), org.mockito.ArgumentMatchers.<RowMapper<?>>any(), any(Object[].class)))
                .thenReturn(List.of());
        CapitalHistoryService svc = new CapitalHistoryService(jdbc, mock(CapitalConfigService.class));
        assertTrue(svc.depositHistory(UUID.randomUUID(), "USDT", 0, null, null, 0, 10).isEmpty());
        verify(jdbc).query(contains("capital_deposit_arrivals"), any(RowMapper.class), any(Object[].class));
    }

    @Test
    void rejectsInvalidDepositStatus() {
        CapitalHistoryService svc =
                new CapitalHistoryService(mock(JdbcTemplate.class), mock(CapitalConfigService.class));
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> svc.depositHistory(UUID.randomUUID(), "USDT", 3, null, null, 0, 10));
        assertEquals("INVALID_STATUS", ex.getCode());
    }

    @Test
    void queriesLedgerForDeposits() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), org.mockito.ArgumentMatchers.<RowMapper<?>>any(), any(Object[].class)))
                .thenReturn(List.of());
        CapitalHistoryService svc = new CapitalHistoryService(jdbc, mock(CapitalConfigService.class));
        assertTrue(svc.depositHistory(UUID.randomUUID(), "USDT", 1, null, null, 0, 10).isEmpty());
    }

    @Test
    void localSourceAddressIsDeterministic() {
        UUID id = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");
        assertEquals(
                "LOCAL-SRC-USDT-aaaaaaaabbbbcccc",
                CapitalHistoryService.localSourceAddress("USDT", id));
    }

    @Test
    void parseIdListAcceptsDashedAndUndashed() {
        UUID id = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");
        assertEquals(List.of(id), CapitalHistoryService.parseIdList(id.toString().replace("-", "")));
        assertEquals(List.of(id), CapitalHistoryService.parseIdList(id.toString()));
    }

    @Test
    void parseIdListRejectsTooMany() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 46; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa");
        }
        BusinessException ex =
                assertThrows(BusinessException.class, () -> CapitalHistoryService.parseIdList(sb.toString()));
        assertEquals("ID_LIST_TOO_LONG", ex.getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    void includeSourceAndTxIdFilter() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID txId = UUID.fromString("11111111-2222-3333-4444-555555555555");
        when(jdbc.query(anyString(), org.mockito.ArgumentMatchers.<RowMapper<?>>any(), any(Object[].class)))
                .thenAnswer(inv -> {
                    String sql = inv.getArgument(0);
                    if (sql.contains("insert_time_ms")) {
                        assertTrue(sql.contains("tx_id = ?"));
                        return List.of();
                    }
                    assertTrue(sql.contains("idempotency_key = ?"));
                    RowMapper<Map<String, Object>> rm = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.getObject("id")).thenReturn(txId);
                    when(rs.getObject("created_at", OffsetDateTime.class))
                            .thenReturn(OffsetDateTime.of(2026, 12, 18, 10, 0, 0, 0, ZoneOffset.UTC));
                    when(rs.getBigDecimal("amount")).thenReturn(new BigDecimal("12.5"));
                    when(rs.getString("asset_code")).thenReturn("USDT");
                    when(rs.getString("deposit_address")).thenReturn("LOCAL-USDT-abcdef0123456789");
                    when(rs.getString("deposit_tag")).thenReturn("");
                    when(rs.getString("idempotency_key")).thenReturn("dep-key-1");
                    return List.of(rm.mapRow(rs, 0));
                });
        CapitalConfigService capital = mock(CapitalConfigService.class);
        when(capital.minConfirm("USDT")).thenReturn(1);
        when(capital.unLockConfirm("USDT")).thenReturn(0);
        CapitalHistoryService svc = new CapitalHistoryService(jdbc, capital);
        List<Map<String, Object>> rows = svc.depositHistory(
                UUID.randomUUID(), "USDT", 1, null, null, 0, 10, true, "dep-key-1");
        assertEquals(1, rows.size());
        assertEquals("dep-key-1", rows.get(0).get("txId"));
        assertEquals("LOCAL-USDT-abcdef0123456789", rows.get(0).get("address"));
        assertTrue(rows.get(0).containsKey("completeTime"));
        assertEquals("1/1", rows.get(0).get("confirmTimes"));
        assertEquals(0, rows.get(0).get("unlockConfirm"));
        assertEquals(0, rows.get(0).get("travelRuleStatus"));
        assertEquals(
                CapitalHistoryService.localSourceAddress("USDT", txId), rows.get(0).get("sourceAddress"));
        verify(jdbc).query(contains("capital_deposit_addresses"), any(RowMapper.class), any(Object[].class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void depositHisrecUsesNetworkConfirmThresholds() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID txId = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");
        when(jdbc.query(anyString(), org.mockito.ArgumentMatchers.<RowMapper<?>>any(), any(Object[].class)))
                .thenAnswer(inv -> {
                    String sql = inv.getArgument(0);
                    if (sql.contains("insert_time_ms")) {
                        return List.of();
                    }
                    RowMapper<Map<String, Object>> rm = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.getObject("id")).thenReturn(txId);
                    when(rs.getObject("created_at", OffsetDateTime.class))
                            .thenReturn(OffsetDateTime.of(2026, 12, 19, 10, 0, 0, 0, ZoneOffset.UTC));
                    when(rs.getBigDecimal("amount")).thenReturn(new BigDecimal("0.5"));
                    when(rs.getString("asset_code")).thenReturn("BTC");
                    when(rs.getString("deposit_address")).thenReturn("LOCAL-BTC-abcdef0123456789");
                    when(rs.getString("deposit_tag")).thenReturn("");
                    when(rs.getString("idempotency_key")).thenReturn("btc-dep-1");
                    return List.of(rm.mapRow(rs, 0));
                });
        CapitalConfigService capital = mock(CapitalConfigService.class);
        when(capital.minConfirm("BTC")).thenReturn(2);
        when(capital.unLockConfirm("BTC")).thenReturn(3);
        CapitalHistoryService svc = new CapitalHistoryService(jdbc, capital);
        List<Map<String, Object>> rows =
                svc.depositHistory(UUID.randomUUID(), "BTC", 1, null, null, 0, 10, false, null);
        assertEquals(1, rows.size());
        assertEquals("2/2", rows.get(0).get("confirmTimes"));
        assertEquals(3, rows.get(0).get("unlockConfirm"));
    }

    @Test
    void withdrawOrderIdRejectsRangeOver7Days() {
        CapitalHistoryService svc =
                new CapitalHistoryService(mock(JdbcTemplate.class), mock(CapitalConfigService.class));
        long end = System.currentTimeMillis();
        long start = end - (8L * 24 * 60 * 60 * 1000);
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> svc.withdrawHistory(
                        UUID.randomUUID(), "USDT", "wd-order-1", null, start, end, 0, 100, null));
        assertEquals("INVALID_TIME_RANGE", ex.getCode());
        assertTrue(ex.getMessage().contains("7 days"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void withdrawHistoryProjectsTransactionFeeAndConfirmNo() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID txId = UUID.fromString("bbbbbbbb-cccc-dddd-eeee-ffffffffffff");
        when(jdbc.query(anyString(), org.mockito.ArgumentMatchers.<RowMapper<?>>any(), any(Object[].class)))
                .thenAnswer(inv -> {
                    RowMapper<Map<String, Object>> rm = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.getObject("id")).thenReturn(txId);
                    when(rs.getObject("created_at", OffsetDateTime.class))
                            .thenReturn(OffsetDateTime.of(2026, 12, 19, 12, 0, 0, 0, ZoneOffset.UTC));
                    when(rs.getBigDecimal("amount")).thenReturn(new BigDecimal("10"));
                    when(rs.getString("asset_code")).thenReturn("USDT");
                    when(rs.getString("apply_address")).thenReturn("LOCAL-USDT-0123456789abcdef");
                    when(rs.getString("apply_network")).thenReturn("LOCAL");
                    when(rs.getString("apply_tag")).thenReturn("memo-42");
                    when(rs.getObject("apply_wallet")).thenReturn(0);
                    when(rs.getInt("apply_status")).thenReturn(6);
                    when(rs.getBoolean("apply_fast")).thenReturn(false);
                    when(rs.getString("idempotency_key")).thenReturn("wd-usdt-1");
                    return List.of(rm.mapRow(rs, 0));
                });
        CapitalConfigService capital = mock(CapitalConfigService.class);
        when(capital.withdrawFee("USDT")).thenReturn(new BigDecimal("1"));
        when(capital.minConfirm("USDT")).thenReturn(1);
        CapitalHistoryService svc = new CapitalHistoryService(jdbc, capital);
        List<Map<String, Object>> rows =
                svc.withdrawHistory(UUID.randomUUID(), "USDT", null, null, null, null, 0, 10, null);
        assertEquals(1, rows.size());
        assertEquals("1", rows.get(0).get("transactionFee"));
        assertEquals(1, rows.get(0).get("confirmNo"));
        assertEquals("wd-usdt-1", rows.get(0).get("withdrawOrderId"));
        assertEquals("memo-42", rows.get(0).get("addressTag"));
        assertTrue(((String) rows.get(0).get("completeTime")).length() > 0);
    }

    @Test
    void rejectsInvalidWithdrawStatus() {
        CapitalHistoryService svc =
                new CapitalHistoryService(mock(JdbcTemplate.class), mock(CapitalConfigService.class));
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> svc.withdrawHistory(UUID.randomUUID(), "USDT", null, 5, null, null, 0, 10, null));
        assertEquals("INVALID_STATUS", ex.getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    void withdrawHistoryPendingTopUpHasEmptyCompleteTime() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID txId = UUID.fromString("cccccccc-dddd-eeee-ffff-000000000001");
        when(jdbc.query(anyString(), org.mockito.ArgumentMatchers.<RowMapper<?>>any(), any(Object[].class)))
                .thenAnswer(inv -> {
                    RowMapper<Map<String, Object>> rm = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.getObject("id")).thenReturn(txId);
                    when(rs.getObject("created_at", OffsetDateTime.class))
                            .thenReturn(OffsetDateTime.of(2026, 12, 19, 13, 0, 0, 0, ZoneOffset.UTC));
                    when(rs.getBigDecimal("amount")).thenReturn(new BigDecimal("2"));
                    when(rs.getString("asset_code")).thenReturn("USDT");
                    when(rs.getString("apply_address")).thenReturn("LOCAL-USDT-0123456789abcdef");
                    when(rs.getString("apply_network")).thenReturn("LOCAL");
                    when(rs.getString("apply_tag")).thenReturn("tag-1");
                    when(rs.getObject("apply_wallet")).thenReturn(0);
                    when(rs.getInt("apply_status")).thenReturn(7);
                    when(rs.getBoolean("apply_fast")).thenReturn(false);
                    when(rs.getString("idempotency_key")).thenReturn("wd-pending-1");
                    return List.of(rm.mapRow(rs, 0));
                });
        CapitalConfigService capital = mock(CapitalConfigService.class);
        when(capital.withdrawFee("USDT")).thenReturn(BigDecimal.ZERO);
        when(capital.minConfirm("USDT")).thenReturn(1);
        CapitalHistoryService svc = new CapitalHistoryService(jdbc, capital);
        List<Map<String, Object>> rows =
                svc.withdrawHistory(UUID.randomUUID(), "USDT", null, 7, null, null, 0, 10, null);
        assertEquals(1, rows.size());
        assertEquals(7, rows.get(0).get("status"));
        assertEquals("tag-1", rows.get(0).get("addressTag"));
        assertEquals("", rows.get(0).get("completeTime"));
    }

    @Test
    void withdrawCompleteTimeEmptyForInProgress() {
        Instant now = Instant.parse("2026-12-19T12:00:00Z");
        assertEquals("", CapitalHistoryService.withdrawCompleteTime(7, now));
        assertEquals("", CapitalHistoryService.withdrawCompleteTime(0, now));
        assertTrue(CapitalHistoryService.withdrawCompleteTime(6, now).length() > 0);
        assertTrue(CapitalHistoryService.withdrawCompleteTime(1, now).length() > 0);
    }
}
