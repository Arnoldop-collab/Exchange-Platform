package com.exchange.core.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.LedgerModels.BalanceView;
import com.exchange.core.ledger.LedgerModels.LedgerTxResult;
import com.exchange.core.ledger.service.LedgerService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;

class AssetTransferServiceTest {

    private static AssetTransferService svc(JdbcTemplate jdbc, LedgerService ledger) {
        return new AssetTransferService(
                jdbc, ledger, mock(CapitalConfigService.class), mock(AssetWalletService.class));
    }

    @Test
    void rejectsUnsupportedTransferType() {
        AssetTransferService svc = svc(mock(JdbcTemplate.class), mock(LedgerService.class));
        assertThrows(
                BusinessException.class,
                () -> svc.transfer(UUID.randomUUID(), "MAIN_UMFUTURE", "USDT", new BigDecimal("1"), "k"));
    }

    @Test
    void requiresTypeForHistory() {
        AssetTransferService svc = svc(mock(JdbcTemplate.class), mock(LedgerService.class));
        assertThrows(
                BusinessException.class,
                () -> svc.transferHistory(UUID.randomUUID(), null, null, null, 1, 10));
    }

    @Test
    @SuppressWarnings("unchecked")
    void mainFundingCallsLedgerAndReturnsTranId() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        UUID userId = UUID.randomUUID();
        UUID spotId = UUID.randomUUID();
        UUID fundingId = UUID.randomUUID();
        UUID txId = UUID.randomUUID();

        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(userId), eq("SPOT")))
                .thenReturn(spotId);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(userId), eq("FUNDING")))
                .thenReturn(fundingId);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("xfer:" + userId + ":idem-1")))
                .thenReturn(null);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("USDT")))
                .thenReturn(8);
        when(ledger.walletTransfer(
                        eq(spotId),
                        eq(fundingId),
                        eq("USDT"),
                        eq(new BigDecimal("1.5")),
                        eq("WALLET_TRANSFER"),
                        eq("MAIN_FUNDING:USDT"),
                        eq("xfer:" + userId + ":idem-1")))
                .thenReturn(new LedgerTxResult(txId, "xfer:" + userId + ":idem-1", false));
        when(jdbc.query(
                        anyString(),
                        any(ResultSetExtractor.class),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any()))
                .thenReturn(42L);

        AssetTransferService transferSvc = svc(jdbc, ledger);
        Map<String, Object> result =
                transferSvc.transfer(userId, "MAIN_FUNDING", "USDT", new BigDecimal("1.5"), "idem-1");
        assertEquals(42L, result.get("tranId"));
        assertEquals(false, result.get("reused"));
        verify(ledger)
                .walletTransfer(
                        eq(spotId),
                        eq(fundingId),
                        eq("USDT"),
                        eq(new BigDecimal("1.5")),
                        eq("WALLET_TRANSFER"),
                        eq("MAIN_FUNDING:USDT"),
                        eq("xfer:" + userId + ":idem-1"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void getFundingAssetProjectsWithdrawingAndBtcValuation() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        CapitalConfigService capital = mock(CapitalConfigService.class);
        AssetWalletService assets = mock(AssetWalletService.class);
        UUID userId = UUID.randomUUID();
        UUID fundingId = UUID.randomUUID();
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(userId), eq("FUNDING")))
                .thenReturn(fundingId);
        when(ledger.listBalances(fundingId))
                .thenReturn(List.of(new BalanceView("USDT", new BigDecimal("100"), BigDecimal.ZERO)));
        when(capital.pendingWithdrawingByAccount(fundingId))
                .thenReturn(Map.of("USDT", new BigDecimal("12.5")));
        when(assets.btcValuationRates()).thenReturn(Map.of("USDT", new BigDecimal("0.00001")));

        AssetTransferService transferSvc = new AssetTransferService(jdbc, ledger, capital, assets);
        List<Map<String, Object>> rows = transferSvc.getFundingAsset(userId, null, true);
        assertEquals(1, rows.size());
        assertEquals("12.5", rows.get(0).get("withdrawing"));
        assertEquals("0.001", rows.get(0).get("btcValuation"));
    }

    @Test
    void supportedTypeConstants() {
        assertTrue(AssetTransferService.TYPE_MAIN_FUNDING.equals("MAIN_FUNDING"));
        assertEquals("FUNDING_MAIN", AssetTransferService.TYPE_FUNDING_MAIN);
    }
}
