package com.exchange.core.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.LedgerModels.LedgerTxResult;
import com.exchange.core.ledger.service.LedgerService;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;

class DepositCreditApplyServiceTest {

    @Test
    void creditApplyRequiresIdOrTx() {
        DepositCreditApplyService svc = new DepositCreditApplyService(
                mock(JdbcTemplate.class), mock(LedgerService.class), mock(CapitalConfigService.class));
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> svc.creditApply(UUID.randomUUID(), UUID.randomUUID(), null, null));
        assertEquals("DEPOSIT_REQUIRED", ex.getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    void creditApplyCreditsWaitingConfirm() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        CapitalConfigService capital = mock(CapitalConfigService.class);
        UUID accountId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID ledgerTx = UUID.randomUUID();
        when(jdbc.query(contains("FOR UPDATE"), any(ResultSetExtractor.class), eq(42L), eq(accountId)))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(true);
                    when(rs.getLong("id")).thenReturn(42L);
                    when(rs.getString("coin")).thenReturn("USDT");
                    when(rs.getBigDecimal("amount")).thenReturn(new BigDecimal("25"));
                    when(rs.getShort("status")).thenReturn((short) DepositCreditApplyService.STATUS_WAITING_CONFIRM);
                    when(rs.getString("tx_id")).thenReturn("arr-tx-1");
                    return ex.extractData(rs);
                });
        when(ledger.simulateDeposit(eq(accountId), eq("USDT"), eq(new BigDecimal("25")), eq("depcredit:42")))
                .thenReturn(new LedgerTxResult(ledgerTx, "depcredit:42", false));
        when(jdbc.update(contains("UPDATE capital_deposit_arrivals"), any(), any(), any(), any(), any(), any()))
                .thenReturn(1);

        Map<String, Object> out =
                new DepositCreditApplyService(jdbc, ledger, capital).creditApply(userId, accountId, 42L, null);
        assertEquals("000000", out.get("code"));
        assertTrue((Boolean) out.get("success"));
        assertTrue((Boolean) out.get("data"));
        verify(capital).assertAboveDepositDust("USDT", new BigDecimal("25"));
        verify(ledger).simulateDeposit(accountId, "USDT", new BigDecimal("25"), "depcredit:42");
    }

    @Test
    void seedRejectsSuccessStatus() {
        CapitalConfigService capital = mock(CapitalConfigService.class);
        DepositCreditApplyService svc =
                new DepositCreditApplyService(mock(JdbcTemplate.class), mock(LedgerService.class), capital);
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> svc.seedArrival(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "USDT",
                        BigDecimal.ONE,
                        "tx",
                        DepositCreditApplyService.STATUS_SUCCESS,
                        "",
                        ""));
        assertEquals("INVALID_STATUS", ex.getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    void seedAcceptsPendingStatus() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        CapitalConfigService capital = mock(CapitalConfigService.class);
        when(jdbc.query(contains("INSERT INTO capital_deposit_arrivals"), any(ResultSetExtractor.class), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(true);
                    when(rs.getLong(1)).thenReturn(99L);
                    return ex.extractData(rs);
                });
        Map<String, Object> out = new DepositCreditApplyService(jdbc, mock(LedgerService.class), capital)
                .seedArrival(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "USDT",
                        BigDecimal.TEN,
                        "pending-tx-1",
                        DepositCreditApplyService.STATUS_PENDING,
                        "",
                        "");
        assertEquals(99L, out.get("depositId"));
        assertEquals(DepositCreditApplyService.STATUS_PENDING, out.get("status"));
    }

    @Test
    void seedRejectsBelowDepositDust() {
        CapitalConfigService capital = mock(CapitalConfigService.class);
        doThrow(new BusinessException("DEPOSIT_DUST", "below", HttpStatus.BAD_REQUEST))
                .when(capital)
                .assertAboveDepositDust(eq("USDT"), eq(new BigDecimal("0.001")));
        DepositCreditApplyService svc =
                new DepositCreditApplyService(mock(JdbcTemplate.class), mock(LedgerService.class), capital);
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> svc.seedArrival(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "USDT",
                        new BigDecimal("0.001"),
                        "tx-dust",
                        DepositCreditApplyService.STATUS_WAITING_CONFIRM,
                        "",
                        ""));
        assertEquals("DEPOSIT_DUST", ex.getCode());
    }
}
