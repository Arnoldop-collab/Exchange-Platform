package com.exchange.core.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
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

class AccountSnapshotServiceTest {

    @Test
    @SuppressWarnings("unchecked")
    void spotSnapshotProjectsTotalAssetOfBtc() {
        UUID accountId = UUID.randomUUID();
        LedgerService ledger = mock(LedgerService.class);
        AssetWalletService assets = mock(AssetWalletService.class);
        when(ledger.listBalances(accountId))
                .thenReturn(List.of(
                        new BalanceView("USDT", new BigDecimal("10"), BigDecimal.ZERO),
                        new BalanceView("BTC", new BigDecimal("0.1"), BigDecimal.ZERO)));
        when(assets.btcValuationRates())
                .thenReturn(Map.of(
                        "USDT", new BigDecimal("0.00001"),
                        "BTC", BigDecimal.ONE));
        AccountSnapshotService svc = new AccountSnapshotService(ledger, assets);
        Map<String, Object> out = svc.snapshot(accountId, "SPOT", null, null, 7);
        assertEquals(200, out.get("code"));
        List<Map<String, Object>> vos = (List<Map<String, Object>>) out.get("snapshotVos");
        assertEquals(1, vos.size());
        assertEquals("spot", vos.get(0).get("type"));
        Map<String, Object> data = (Map<String, Object>) vos.get(0).get("data");
        // 10 * 0.00001 + 0.1 * 1 = 0.1001
        assertEquals("0.1001", data.get("totalAssetOfBtc"));
        List<Map<String, Object>> bals = (List<Map<String, Object>>) data.get("balances");
        assertEquals(2, bals.size());
    }

    @Test
    void rejectsNonSpot() {
        AccountSnapshotService svc =
                new AccountSnapshotService(mock(LedgerService.class), mock(AssetWalletService.class));
        BusinessException ex =
                assertThrows(BusinessException.class, () -> svc.snapshot(UUID.randomUUID(), "FUTURES", null, null, 7));
        assertEquals("UNSUPPORTED_SNAPSHOT_TYPE", ex.getCode());
    }
}
