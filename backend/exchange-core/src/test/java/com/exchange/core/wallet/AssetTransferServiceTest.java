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
import com.exchange.core.ledger.LedgerModels.LedgerTxResult;
import com.exchange.core.ledger.service.LedgerService;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;

class AssetTransferServiceTest {

    @Test
    void rejectsUnsupportedTransferType() {
        AssetTransferService svc =
                new AssetTransferService(mock(JdbcTemplate.class), mock(LedgerService.class));
        assertThrows(
                BusinessException.class,
                () -> svc.transfer(UUID.randomUUID(), "MAIN_UMFUTURE", "USDT", new BigDecimal("1"), "k"));
    }

    @Test
    void requiresTypeForHistory() {
        AssetTransferService svc =
                new AssetTransferService(mock(JdbcTemplate.class), mock(LedgerService.class));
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

        AssetTransferService svc = new AssetTransferService(jdbc, ledger);
        Map<String, Object> result =
                svc.transfer(userId, "MAIN_FUNDING", "USDT", new BigDecimal("1.5"), "idem-1");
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
    void supportedTypeConstants() {
        assertTrue(AssetTransferService.TYPE_MAIN_FUNDING.equals("MAIN_FUNDING"));
        assertEquals("FUNDING_MAIN", AssetTransferService.TYPE_FUNDING_MAIN);
    }
}
