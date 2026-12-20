package com.exchange.core.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.exchange.core.ledger.LedgerModels.BalanceView;
import com.exchange.core.ledger.service.LedgerService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;

class WalletBalanceServiceTest {

    @Test
    @SuppressWarnings("unchecked")
    void balancesProjectsPerWalletWithdrawing() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        AssetTransferService transfer = mock(AssetTransferService.class);
        CapitalConfigService capital = mock(CapitalConfigService.class);

        UUID userId = UUID.randomUUID();
        UUID spotId = UUID.randomUUID();
        UUID fundingId = UUID.randomUUID();
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(userId))).thenReturn(spotId);
        when(transfer.ensureFundingAccount(userId)).thenReturn(fundingId);
        when(ledger.listBalances(spotId))
                .thenReturn(List.of(new BalanceView("USDT", new BigDecimal("100"), BigDecimal.ZERO)));
        when(ledger.listBalances(fundingId)).thenReturn(List.of());
        when(capital.pendingWithdrawingByAccount(spotId))
                .thenReturn(Map.of("USDT", new BigDecimal("12.5")));
        when(capital.pendingWithdrawingByAccount(fundingId)).thenReturn(Map.of());

        WalletBalanceService svc = new WalletBalanceService(jdbc, ledger, transfer, capital);
        List<Map<String, Object>> rows = svc.balances(userId, "USDT", true);
        assertEquals(2, rows.size());
        assertEquals("Spot", rows.get(0).get("walletName"));
        List<Map<String, Object>> spotAssets = (List<Map<String, Object>>) rows.get(0).get("assetBalances");
        assertEquals(1, spotAssets.size());
        assertEquals("12.5", spotAssets.get(0).get("withdrawing"));
        assertEquals("100", spotAssets.get(0).get("free"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void balancesIncludesWithdrawingOnlyAsset() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        AssetTransferService transfer = mock(AssetTransferService.class);
        CapitalConfigService capital = mock(CapitalConfigService.class);

        UUID userId = UUID.randomUUID();
        UUID spotId = UUID.randomUUID();
        UUID fundingId = UUID.randomUUID();
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(userId))).thenReturn(spotId);
        when(transfer.ensureFundingAccount(userId)).thenReturn(fundingId);
        when(ledger.listBalances(spotId)).thenReturn(List.of());
        when(ledger.listBalances(fundingId)).thenReturn(List.of());
        when(capital.pendingWithdrawingByAccount(spotId))
                .thenReturn(Map.of("BTC", new BigDecimal("0.01")));
        when(capital.pendingWithdrawingByAccount(fundingId)).thenReturn(Map.of());

        List<Map<String, Object>> spotAssets =
                (List<Map<String, Object>>)
                        new WalletBalanceService(jdbc, ledger, transfer, capital)
                                .balances(userId, "BTC", true)
                                .get(0)
                                .get("assetBalances");
        assertEquals(1, spotAssets.size());
        assertEquals("BTC", spotAssets.get(0).get("asset"));
        assertEquals("0", spotAssets.get(0).get("free"));
        assertEquals("0.01", spotAssets.get(0).get("withdrawing"));
    }

    @Test
    void balancesOmitsDetailWhenNotRequested() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        AssetTransferService transfer = mock(AssetTransferService.class);
        CapitalConfigService capital = mock(CapitalConfigService.class);
        UUID userId = UUID.randomUUID();
        UUID spotId = UUID.randomUUID();
        UUID fundingId = UUID.randomUUID();
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(userId))).thenReturn(spotId);
        when(transfer.ensureFundingAccount(userId)).thenReturn(fundingId);
        when(ledger.listBalances(any())).thenReturn(List.of());

        Map<String, Object> spot =
                new WalletBalanceService(jdbc, ledger, transfer, capital).balances(userId, "BTC", false).get(0);
        assertEquals(false, spot.containsKey("assetBalances"));
    }
}
