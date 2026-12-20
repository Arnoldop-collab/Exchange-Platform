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
import com.exchange.core.ledger.LedgerModels.BalanceView;
import com.exchange.core.ledger.service.LedgerService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;

class SubAccountServiceTest {

    @Test
    void createVirtualRejectsBadString() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), any())).thenReturn(UUID.randomUUID());
        SubAccountService svc = newSvc(jdbc);
        assertThrows(
                BusinessException.class, () -> svc.createVirtual(UUID.randomUUID(), "ab"));
        assertThrows(
                BusinessException.class, () -> svc.createVirtual(UUID.randomUUID(), "bad name!"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void createVirtualReusesExisting() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID master = UUID.randomUUID();
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(master))).thenReturn(UUID.randomUUID());
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(master), anyString()))
                .thenAnswer(inv -> {
                    Map<String, Object> m = new java.util.LinkedHashMap<>();
                    m.put("email", "alice_virtual@local-sub.invalid");
                    m.put("spotAccountId", UUID.randomUUID());
                    return m;
                });
        SubAccountService svc = newSvc(jdbc);
        Map<String, Object> out = svc.createVirtual(master, "alice");
        assertEquals("alice_virtual@local-sub.invalid", out.get("email"));
        assertEquals(true, out.get("reused"));
    }

    @Test
    void subAddressRequiresKnownSub() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID master = UUID.randomUUID();
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(master), anyString()))
                .thenReturn(null);
        SubAccountService svc = newSvc(jdbc);
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> svc.depositSubAddress(master, "missing@x", "USDT", "LOCAL"));
        assertEquals("SUB_ACCOUNT_NOT_FOUND", ex.getCode());
    }

    @Test
    void subHisrecRejectsBadStatus() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID master = UUID.randomUUID();
        UUID account = UUID.randomUUID();
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(master), anyString()))
                .thenReturn(account);
        SubAccountService svc = newSvc(jdbc);
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> svc.depositSubHistory(master, "a@b", null, 2, null, null, 10, 0));
        assertEquals("INVALID_STATUS", ex.getCode());
        assertTrue(ex.getMessage().contains("0, 1 or 6") || "INVALID_STATUS".equals(ex.getCode()));
    }

    @Test
    @SuppressWarnings("unchecked")
    void statusProjectsFlags() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID master = UUID.randomUUID();
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(master))).thenReturn(UUID.randomUUID());
        when(jdbc.query(anyString(), any(org.springframework.jdbc.core.RowMapper.class), eq(master)))
                .thenAnswer(inv -> {
                    var rm = inv.getArgument(1, org.springframework.jdbc.core.RowMapper.class);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.getString("email")).thenReturn("alice_virtual@local-sub.invalid");
                    when(rs.getString("status")).thenReturn("ACTIVE");
                    when(rs.getObject(eq("created_at"), eq(java.time.OffsetDateTime.class)))
                            .thenReturn(java.time.OffsetDateTime.parse("2026-01-01T00:00:00Z"));
                    return List.of(rm.mapRow(rs, 0));
                });
        SubAccountService svc = newSvc(jdbc);
        List<Map<String, Object>> rows = svc.status(master, null);
        assertEquals(1, rows.size());
        assertEquals(true, rows.get(0).get("isSubUserEnabled"));
        assertEquals(false, rows.get(0).get("isMarginEnabled"));
        assertEquals(false, rows.get(0).get("isFutureEnabled"));
        assertEquals(0L, rows.get(0).get("mobile"));
    }

    @Test
    void setFreezeRequiresEmail() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID master = UUID.randomUUID();
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(master))).thenReturn(UUID.randomUUID());
        SubAccountService svc = newSvc(jdbc);
        BusinessException ex =
                assertThrows(BusinessException.class, () -> svc.setFreeze(master, " ", true));
        assertEquals("EMAIL_REQUIRED", ex.getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    void assetsV3ReturnsNumericAmounts() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID master = UUID.randomUUID();
        UUID spot = UUID.randomUUID();
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(master))).thenReturn(UUID.randomUUID());
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(master), anyString()))
                .thenReturn(spot);
        CapitalConfigService capital = mock(CapitalConfigService.class);
        when(capital.pendingWithdrawingByCoin(spot)).thenReturn(Map.of());
        LedgerService ledger = mock(LedgerService.class);
        when(ledger.listBalances(spot))
                .thenReturn(List.of(new BalanceView("USDT", new BigDecimal("10.50"), BigDecimal.ZERO)));
        SubAccountService svc =
                new SubAccountService(
                        jdbc, capital, mock(CapitalHistoryService.class), ledger, mock(AssetWalletService.class));
        Map<String, Object> out = svc.assets(master, "alice_virtual@local-sub.invalid", false);
        List<Map<String, Object>> balances = (List<Map<String, Object>>) out.get("balances");
        assertEquals(1, balances.size());
        assertEquals("USDT", balances.get(0).get("asset"));
        assertTrue(balances.get(0).get("free") instanceof BigDecimal);
        assertEquals(0, new BigDecimal("10.50").compareTo((BigDecimal) balances.get(0).get("free")));
    }

    @Test
    @SuppressWarnings("unchecked")
    void assetsV4ReturnsStringAmounts() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID master = UUID.randomUUID();
        UUID spot = UUID.randomUUID();
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(master))).thenReturn(UUID.randomUUID());
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(master), anyString()))
                .thenReturn(spot);
        CapitalConfigService capital = mock(CapitalConfigService.class);
        when(capital.pendingWithdrawingByCoin(spot)).thenReturn(Map.of("USDT", new BigDecimal("1")));
        LedgerService ledger = mock(LedgerService.class);
        when(ledger.listBalances(spot))
                .thenReturn(List.of(new BalanceView("USDT", new BigDecimal("2"), BigDecimal.ZERO)));
        SubAccountService svc =
                new SubAccountService(
                        jdbc, capital, mock(CapitalHistoryService.class), ledger, mock(AssetWalletService.class));
        Map<String, Object> out = svc.assets(master, "alice_virtual@local-sub.invalid", true);
        List<Map<String, Object>> balances = (List<Map<String, Object>>) out.get("balances");
        assertEquals("2", balances.get(0).get("free"));
        assertEquals("1", balances.get(0).get("withdrawing"));
        assertEquals("0", balances.get(0).get("freeze"));
    }

    @Test
    void assetsRequiresEmail() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID master = UUID.randomUUID();
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(master))).thenReturn(UUID.randomUUID());
        SubAccountService svc = newSvc(jdbc);
        BusinessException ex =
                assertThrows(BusinessException.class, () -> svc.assets(master, " ", false));
        assertEquals("EMAIL_REQUIRED", ex.getCode());
    }

    @Test
    void universalTransferRejectsNonSpot() {
        SubAccountService svc = newSvc(mock(JdbcTemplate.class));
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> svc.universalTransfer(
                        UUID.randomUUID(),
                        null,
                        "sub@x",
                        "USDT_FUTURE",
                        "SPOT",
                        "USDT",
                        new BigDecimal("1"),
                        "cid"));
        assertEquals("ACCOUNT_TYPE_UNSUPPORTED", ex.getCode());
    }

    @Test
    void transferHistoryRejectsBothEmails() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID master = UUID.randomUUID();
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(master)))
                .thenReturn(UUID.randomUUID(), "master@test.local");
        SubAccountService svc = newSvc(jdbc);
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> svc.transferHistory(master, "a@b", "c@d", null, null, 1, 10));
        assertEquals("INVALID_EMAIL_FILTER", ex.getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    void listMapsSubAccounts() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID master = UUID.randomUUID();
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(master))).thenReturn(UUID.randomUUID());
        when(jdbc.query(anyString(), any(org.springframework.jdbc.core.RowMapper.class), any(), any(), any()))
                .thenAnswer(inv -> {
                    var rm = inv.getArgument(1, org.springframework.jdbc.core.RowMapper.class);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.getString("email")).thenReturn("alice_virtual@local-sub.invalid");
                    when(rs.getString("status")).thenReturn("ACTIVE");
                    when(rs.getObject(eq("created_at"), eq(java.time.OffsetDateTime.class)))
                            .thenReturn(java.time.OffsetDateTime.parse("2026-01-01T00:00:00Z"));
                    return java.util.List.of(rm.mapRow(rs, 0));
                });
        SubAccountService svc = newSvc(jdbc);
        Map<String, Object> out = svc.list(master, null, "false", 1, 10);
        List<Map<String, Object>> rows = (List<Map<String, Object>>) out.get("subAccounts");
        assertEquals(1, rows.size());
        assertEquals(false, rows.get(0).get("isFreeze"));
        assertEquals("alice_virtual@local-sub.invalid", rows.get(0).get("email"));
    }

    private static SubAccountService newSvc(JdbcTemplate jdbc) {
        return new SubAccountService(
                jdbc,
                mock(CapitalConfigService.class),
                mock(CapitalHistoryService.class),
                mock(LedgerService.class),
                mock(AssetWalletService.class));
    }
}
