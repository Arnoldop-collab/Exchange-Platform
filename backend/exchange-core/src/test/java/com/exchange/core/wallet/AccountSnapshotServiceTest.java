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
    void spotSnapshotIncludesBalances() {
        UUID accountId = UUID.randomUUID();
        LedgerService ledger = mock(LedgerService.class);
        when(ledger.listBalances(accountId))
                .thenReturn(List.of(new BalanceView("USDT", new BigDecimal("10"), BigDecimal.ZERO)));
        AccountSnapshotService svc = new AccountSnapshotService(ledger);
        Map<String, Object> out = svc.snapshot(accountId, "SPOT", null, null, 7);
        assertEquals(200, out.get("code"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> vos = (List<Map<String, Object>>) out.get("snapshotVos");
        assertEquals(1, vos.size());
        assertEquals("spot", vos.get(0).get("type"));
    }

    @Test
    void rejectsNonSpot() {
        AccountSnapshotService svc = new AccountSnapshotService(mock(LedgerService.class));
        BusinessException ex =
                assertThrows(BusinessException.class, () -> svc.snapshot(UUID.randomUUID(), "FUTURES", null, null, 7));
        assertEquals("UNSUPPORTED_SNAPSHOT_TYPE", ex.getCode());
    }
}
