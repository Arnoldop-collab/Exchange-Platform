package com.exchange.core.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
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

class WithdrawApplyServiceTest {

    @Test
    void toBinanceIdStripsDashes() {
        UUID id = UUID.fromString("7213fea8-e94b-4a55-93d5-07237e5a555b");
        assertEquals("7213fea8e94b4a5593d507237e5a555b", WithdrawApplyService.toBinanceId(id));
    }

    @Test
    void rejectsInvalidWalletType() {
        WithdrawApplyService svc = new WithdrawApplyService(
                mock(JdbcTemplate.class),
                mock(LedgerService.class),
                mock(WithdrawAddressService.class),
                mock(AssetTransferService.class),
                mock(WithdrawQuotaService.class),
                mock(FastWithdrawSwitchService.class),
                mock(CapitalConfigService.class));
        assertThrows(
                BusinessException.class,
                () -> svc.apply(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "USDT",
                        "LOCAL-USDT-x",
                        BigDecimal.ONE,
                        "LOCAL",
                        "",
                        "oid",
                        2));
    }

    @Test
    void rejectsWhenWhitelistMissing() {
        WithdrawAddressService whitelist = mock(WithdrawAddressService.class);
        UUID spotId = UUID.randomUUID();
        when(whitelist.hasWhitelist(spotId, "USDT")).thenReturn(false);
        WithdrawApplyService svc = new WithdrawApplyService(
                mock(JdbcTemplate.class),
                mock(LedgerService.class),
                whitelist,
                mock(AssetTransferService.class),
                mock(WithdrawQuotaService.class),
                mock(FastWithdrawSwitchService.class),
                mock(CapitalConfigService.class));
        assertThrows(
                BusinessException.class,
                () -> svc.apply(
                        UUID.randomUUID(),
                        spotId,
                        "USDT",
                        "LOCAL-USDT-x",
                        BigDecimal.ONE,
                        "LOCAL",
                        "",
                        "oid",
                        0));
    }

    @Test
    @SuppressWarnings("unchecked")
    void fundingWalletDebitsFundingAccount() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        WithdrawAddressService whitelist = mock(WithdrawAddressService.class);
        AssetTransferService transfers = mock(AssetTransferService.class);
        WithdrawQuotaService quota = mock(WithdrawQuotaService.class);
        FastWithdrawSwitchService fast = mock(FastWithdrawSwitchService.class);
        CapitalConfigService capital = mock(CapitalConfigService.class);
        UUID userId = UUID.randomUUID();
        UUID spotId = UUID.randomUUID();
        UUID fundingId = UUID.randomUUID();
        UUID txId = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");

        when(transfers.ensureFundingAccount(userId)).thenReturn(fundingId);
        when(whitelist.hasWhitelist(spotId, "USDT")).thenReturn(true);
        when(fast.isEnabled(userId)).thenReturn(false);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(fundingId), eq("wd-f1")))
                .thenReturn(null);
        when(ledger.simulateWithdraw(eq(fundingId), eq("USDT"), eq(new BigDecimal("2")), eq("wd-f1")))
                .thenReturn(new LedgerTxResult(txId, "wd-f1", false));
        when(jdbc.update(anyString(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(1);

        WithdrawApplyService svc =
                new WithdrawApplyService(jdbc, ledger, whitelist, transfers, quota, fast, capital);
        Map<String, Object> out = svc.apply(
                userId, spotId, "USDT", "LOCAL-USDT-x", new BigDecimal("2"), "LOCAL", "", "wd-f1", 1);
        assertEquals("aaaaaaaabbbbccccddddeeeeeeeeeeee", out.get("id"));
        assertEquals(1, out.get("walletType"));
        assertFalse((Boolean) out.get("fastWithdraw"));
        assertEquals(0, out.get("transferType"));
        verify(quota).assertWithinQuota(userId, "USDT", new BigDecimal("2"));
        verify(ledger).simulateWithdraw(fundingId, "USDT", new BigDecimal("2"), "wd-f1");
        verify(whitelist).assertWithdrawAllowed(spotId, "USDT", "LOCAL-USDT-x", "LOCAL", "");
    }

    @Test
    @SuppressWarnings("unchecked")
    void fastWithdrawProjectsInternalTransfer() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        WithdrawAddressService whitelist = mock(WithdrawAddressService.class);
        AssetTransferService transfers = mock(AssetTransferService.class);
        WithdrawQuotaService quota = mock(WithdrawQuotaService.class);
        FastWithdrawSwitchService fast = mock(FastWithdrawSwitchService.class);
        CapitalConfigService capital = mock(CapitalConfigService.class);
        UUID userId = UUID.randomUUID();
        UUID spotId = UUID.randomUUID();
        UUID txId = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");

        when(whitelist.hasWhitelist(spotId, "USDT")).thenReturn(true);
        when(fast.isEnabled(userId)).thenReturn(true);
        when(capital.withdrawInternalMin("USDT")).thenReturn(new BigDecimal("1"));
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(spotId), eq("wd-fast")))
                .thenReturn(null);
        when(ledger.simulateWithdraw(eq(spotId), eq("USDT"), eq(new BigDecimal("3")), eq("wd-fast")))
                .thenReturn(new LedgerTxResult(txId, "wd-fast", false));
        when(jdbc.update(anyString(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(1);

        WithdrawApplyService svc =
                new WithdrawApplyService(jdbc, ledger, whitelist, transfers, quota, fast, capital);
        Map<String, Object> out = svc.apply(
                userId, spotId, "USDT", "LOCAL-USDT-x", new BigDecimal("3"), "LOCAL", "", "wd-fast", 0);
        assertTrue((Boolean) out.get("fastWithdraw"));
        assertEquals(1, out.get("transferType"));
    }

    @Test
    void fastWithdrawRejectsBelowInternalMin() {
        WithdrawAddressService whitelist = mock(WithdrawAddressService.class);
        FastWithdrawSwitchService fast = mock(FastWithdrawSwitchService.class);
        CapitalConfigService capital = mock(CapitalConfigService.class);
        UUID userId = UUID.randomUUID();
        UUID spotId = UUID.randomUUID();
        when(whitelist.hasWhitelist(spotId, "USDT")).thenReturn(true);
        when(fast.isEnabled(userId)).thenReturn(true);
        when(capital.withdrawInternalMin("USDT")).thenReturn(new BigDecimal("1"));

        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(spotId), eq("wd-tiny")))
                .thenReturn(null);
        WithdrawApplyService svc = new WithdrawApplyService(
                jdbc,
                mock(LedgerService.class),
                whitelist,
                mock(AssetTransferService.class),
                mock(WithdrawQuotaService.class),
                fast,
                capital);
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> svc.apply(
                        userId,
                        spotId,
                        "USDT",
                        "LOCAL-USDT-x",
                        new BigDecimal("0.5"),
                        "LOCAL",
                        "",
                        "wd-tiny",
                        0));
        assertEquals("WITHDRAW_INTERNAL_MIN", ex.getCode());
    }
}
