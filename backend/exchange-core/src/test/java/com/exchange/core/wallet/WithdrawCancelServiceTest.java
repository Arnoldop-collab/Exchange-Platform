package com.exchange.core.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.exchange.core.account.FastWithdrawSwitchService;
import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.LedgerModels.LedgerTxResult;
import com.exchange.core.ledger.service.LedgerService;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;

class WithdrawCancelServiceTest {

    @Test
    @SuppressWarnings("unchecked")
    void cancelPendingCreditsBack() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        UUID userId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        UUID ledgerTxId = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");
        UUID cancelTx = UUID.randomUUID();
        when(jdbc.query(contains("capital_withdraw_applies"), any(ResultSetExtractor.class), eq(ledgerTxId)))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(true);
                    when(rs.getObject("ledger_tx_id")).thenReturn(ledgerTxId);
                    when(rs.getObject("account_id")).thenReturn(accountId);
                    when(rs.getString("coin")).thenReturn("USDT");
                    when(rs.getBigDecimal("amount")).thenReturn(new BigDecimal("5"));
                    when(rs.getInt("status")).thenReturn(WithdrawApplyService.STATUS_PENDING_TOP_UP);
                    when(rs.getString("withdraw_order_id")).thenReturn("wd-pending-1");
                    when(rs.getObject("cancel_ledger_tx_id")).thenReturn(null);
                    when(rs.getObject("user_id")).thenReturn(userId);
                    return ex.extractData(rs);
                });
        when(ledger.simulateDeposit(eq(accountId), eq("USDT"), eq(new BigDecimal("5")), eq("wdcancel:wd-pending-1")))
                .thenReturn(new LedgerTxResult(cancelTx, "wdcancel:wd-pending-1", false));
        when(jdbc.update(anyString(), any(), any(), any(), any())).thenReturn(1);

        WithdrawApplyService svc = new WithdrawApplyService(
                jdbc, ledger, mock(WithdrawAddressService.class), mock(AssetTransferService.class),
                mock(WithdrawQuotaService.class), mock(FastWithdrawSwitchService.class),
                mock(CapitalConfigService.class));
        Map<String, Object> out = svc.cancel(userId, "aaaaaaaabbbbccccddddeeeeeeeeeeee");
        assertTrue((Boolean) out.get("success"));
        assertEquals(WithdrawApplyService.STATUS_CANCELLED, out.get("status"));
        verify(ledger).simulateDeposit(accountId, "USDT", new BigDecimal("5"), "wdcancel:wd-pending-1");
    }

    @Test
    @SuppressWarnings("unchecked")
    void rejectPendingCreditsBack() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        UUID userId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        UUID ledgerTxId = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");
        UUID rejectTx = UUID.randomUUID();
        when(jdbc.query(contains("capital_withdraw_applies"), any(ResultSetExtractor.class), eq(ledgerTxId)))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(true);
                    when(rs.getObject("ledger_tx_id")).thenReturn(ledgerTxId);
                    when(rs.getObject("account_id")).thenReturn(accountId);
                    when(rs.getString("coin")).thenReturn("USDT");
                    when(rs.getBigDecimal("amount")).thenReturn(new BigDecimal("5"));
                    when(rs.getInt("status")).thenReturn(WithdrawApplyService.STATUS_PENDING_TOP_UP);
                    when(rs.getString("withdraw_order_id")).thenReturn("wd-pending-rej");
                    when(rs.getObject("user_id")).thenReturn(userId);
                    return ex.extractData(rs);
                });
        when(ledger.simulateDeposit(
                        eq(accountId), eq("USDT"), eq(new BigDecimal("5")), eq("wdreject:wd-pending-rej")))
                .thenReturn(new LedgerTxResult(rejectTx, "wdreject:wd-pending-rej", false));
        when(jdbc.update(anyString(), any(), any(), any(), any())).thenReturn(1);

        WithdrawApplyService svc = new WithdrawApplyService(
                jdbc,
                ledger,
                mock(WithdrawAddressService.class),
                mock(AssetTransferService.class),
                mock(WithdrawQuotaService.class),
                mock(FastWithdrawSwitchService.class),
                mock(CapitalConfigService.class));
        Map<String, Object> out = svc.reject(userId, "aaaaaaaabbbbccccddddeeeeeeeeeeee");
        assertTrue((Boolean) out.get("success"));
        assertEquals(WithdrawApplyService.STATUS_REJECTED, out.get("status"));
        verify(ledger).simulateDeposit(accountId, "USDT", new BigDecimal("5"), "wdreject:wd-pending-rej");
    }

    @Test
    @SuppressWarnings("unchecked")
    void completePendingMarksCompleted() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID userId = UUID.randomUUID();
        UUID ledgerTxId = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");
        when(jdbc.query(contains("capital_withdraw_applies"), any(ResultSetExtractor.class), eq(ledgerTxId)))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(true);
                    when(rs.getObject("ledger_tx_id")).thenReturn(ledgerTxId);
                    when(rs.getObject("account_id")).thenReturn(UUID.randomUUID());
                    when(rs.getString("coin")).thenReturn("USDT");
                    when(rs.getBigDecimal("amount")).thenReturn(new BigDecimal("5"));
                    when(rs.getInt("status")).thenReturn(WithdrawApplyService.STATUS_PENDING_TOP_UP);
                    when(rs.getString("withdraw_order_id")).thenReturn("wd-pending-2");
                    when(rs.getObject("user_id")).thenReturn(userId);
                    return ex.extractData(rs);
                });
        when(jdbc.update(anyString(), any(), any(), any())).thenReturn(1);
        WithdrawApplyService svc = new WithdrawApplyService(
                jdbc,
                mock(LedgerService.class),
                mock(WithdrawAddressService.class),
                mock(AssetTransferService.class),
                mock(WithdrawQuotaService.class),
                mock(FastWithdrawSwitchService.class),
                mock(CapitalConfigService.class));
        Map<String, Object> out = svc.complete(userId, "aaaaaaaabbbbccccddddeeeeeeeeeeee");
        assertTrue((Boolean) out.get("success"));
        assertEquals(WithdrawApplyService.STATUS_COMPLETED, out.get("status"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void cancelRejectsCompleted() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID userId = UUID.randomUUID();
        UUID ledgerTxId = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");
        when(jdbc.query(contains("capital_withdraw_applies"), any(ResultSetExtractor.class), eq(ledgerTxId)))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(true);
                    when(rs.getObject("ledger_tx_id")).thenReturn(ledgerTxId);
                    when(rs.getObject("account_id")).thenReturn(UUID.randomUUID());
                    when(rs.getString("coin")).thenReturn("USDT");
                    when(rs.getBigDecimal("amount")).thenReturn(new BigDecimal("5"));
                    when(rs.getInt("status")).thenReturn(WithdrawApplyService.STATUS_COMPLETED);
                    when(rs.getString("withdraw_order_id")).thenReturn("wd-done");
                    when(rs.getObject("cancel_ledger_tx_id")).thenReturn(null);
                    when(rs.getObject("user_id")).thenReturn(userId);
                    return ex.extractData(rs);
                });
        WithdrawApplyService svc = new WithdrawApplyService(
                jdbc,
                mock(LedgerService.class),
                mock(WithdrawAddressService.class),
                mock(AssetTransferService.class),
                mock(WithdrawQuotaService.class),
                mock(FastWithdrawSwitchService.class),
                mock(CapitalConfigService.class));
        BusinessException ex =
                assertThrows(BusinessException.class, () -> svc.cancel(userId, "aaaaaaaabbbbccccddddeeeeeeeeeeee"));
        assertEquals("WITHDRAW_NOT_CANCELABLE", ex.getCode());
    }
}
