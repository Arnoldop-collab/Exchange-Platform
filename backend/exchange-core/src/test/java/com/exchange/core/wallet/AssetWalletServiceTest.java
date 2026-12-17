package com.exchange.core.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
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
import org.springframework.jdbc.core.RowMapper;

class AssetWalletServiceTest {

    @Test
    void bpsToRate() {
        assertEquals("0.001", AssetWalletService.bpsToRate(10));
        assertEquals("0", AssetWalletService.bpsToRate(0));
    }

    @Test
    @SuppressWarnings("unchecked")
    void tradeFeeMapsCommissions() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenAnswer(inv -> {
            RowMapper<Map<String, Object>> rm = inv.getArgument(1);
            java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
            when(rs.getString("symbol")).thenReturn("BTCUSDT");
            when(rs.getInt("maker_fee_bps")).thenReturn(10);
            when(rs.getInt("taker_fee_bps")).thenReturn(10);
            return List.of(rm.mapRow(rs, 0));
        });
        AssetWalletService svc = new AssetWalletService(jdbc, ledger);
        List<Map<String, Object>> fees = svc.tradeFee("BTCUSDT");
        assertEquals(1, fees.size());
        assertEquals("0.001", fees.get(0).get("makerCommission"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void assetDetailWithdrawDisabled() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenAnswer(inv -> {
            RowMapper<Map<String, Object>> rm = inv.getArgument(1);
            java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
            when(rs.getString("code")).thenReturn("BTC");
            when(rs.getString("name")).thenReturn("Bitcoin");
            return List.of(rm.mapRow(rs, 0));
        });
        AssetWalletService svc = new AssetWalletService(jdbc, ledger);
        Map<String, Object> detail = svc.assetDetail("BTC");
        Map<String, Object> btc = (Map<String, Object>) detail.get("BTC");
        assertFalse((Boolean) btc.get("withdrawStatus"));
        assertEquals(true, btc.get("depositStatus"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void unknownSymbolRejected() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());
        AssetWalletService svc = new AssetWalletService(jdbc, ledger);
        assertThrows(BusinessException.class, () -> svc.tradeFee("NOSYMBOL"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void getUserAssetOmitsZeroAndValuesBtc() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        UUID accountId = UUID.randomUUID();
        when(ledger.listBalances(accountId))
                .thenReturn(List.of(
                        new BalanceView("USDT", new BigDecimal("10"), BigDecimal.ZERO),
                        new BalanceView("ETH", BigDecimal.ZERO, BigDecimal.ZERO)));
        when(jdbc.query(anyString(), any(ResultSetExtractor.class))).thenAnswer(inv -> {
            ResultSetExtractor<?> ex = inv.getArgument(1);
            java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
            when(rs.next()).thenReturn(true, false);
            when(rs.getString("asset_code")).thenReturn("USDT");
            when(rs.getBigDecimal("to_btc_rate")).thenReturn(new BigDecimal("0.00001"));
            return ex.extractData(rs);
        });

        AssetWalletService svc = new AssetWalletService(jdbc, ledger);
        List<Map<String, Object>> rows = svc.getUserAsset(accountId, null, true);
        assertEquals(1, rows.size());
        assertEquals("USDT", rows.get(0).get("asset"));
        assertEquals("10", rows.get(0).get("free"));
        assertEquals("0.0001", rows.get(0).get("btcValuation"));
        assertTrue(rows.get(0).containsKey("freeze"));
    }

    @Test
    void getUserAssetUnknownAssetRejected() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), any())).thenReturn(null);
        AssetWalletService svc = new AssetWalletService(jdbc, ledger);
        assertThrows(
                BusinessException.class,
                () -> svc.getUserAsset(UUID.randomUUID(), "NOSUCH", false));
    }
}
