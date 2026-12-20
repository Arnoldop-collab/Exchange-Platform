package com.exchange.core.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.exchange.core.account.VipFeeService;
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

    private static VipFeeService vip0() {
        VipFeeService vip = mock(VipFeeService.class);
        when(vip.vipLevel(any())).thenReturn(0);
        return vip;
    }

    private static CapitalConfigService capital() {
        CapitalConfigService capital = mock(CapitalConfigService.class);
        when(capital.withdrawMin(anyString())).thenReturn(BigDecimal.ZERO);
        when(capital.withdrawFee(anyString())).thenReturn(BigDecimal.ZERO);
        when(capital.pendingWithdrawingByCoin(any())).thenReturn(Map.of());
        when(capital.networkLimits(anyString())).thenReturn(CapitalConfigService.NetworkLimits.DEFAULTS);
        return capital;
    }

    private static CapitalConfigService.NetworkLimits limits(
            boolean depositEnable, boolean withdrawEnable, boolean busy, String specialTips) {
        CapitalConfigService.NetworkLimits d = CapitalConfigService.NetworkLimits.DEFAULTS;
        return new CapitalConfigService.NetworkLimits(
                d.withdrawInternalMin(),
                d.depositDust(),
                new BigDecimal("0.0001"),
                d.withdrawMax(),
                d.minConfirm(),
                d.unLockConfirm(),
                new BigDecimal("0.0005"),
                d.estimatedArrivalTime(),
                depositEnable,
                withdrawEnable,
                busy,
                d.withdrawIntegerMultiple(),
                d.denomination(),
                d.withdrawTag(),
                d.contractAddress(),
                d.contractAddressUrl(),
                specialTips == null ? "" : specialTips,
                d.specialWithdrawTips(),
                d.networkName());
    }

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
        AssetWalletService svc = new AssetWalletService(jdbc, ledger, vip0(), capital());
        List<Map<String, Object>> fees = svc.tradeFee(UUID.randomUUID(), "BTCUSDT");
        assertEquals(1, fees.size());
        assertEquals("0.001", fees.get(0).get("makerCommission"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void tradeFeeAppliesVipDiscount() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        VipFeeService vip = mock(VipFeeService.class);
        UUID userId = UUID.randomUUID();
        when(vip.vipLevel(userId)).thenReturn(5);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenAnswer(inv -> {
            RowMapper<Map<String, Object>> rm = inv.getArgument(1);
            java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
            when(rs.getString("symbol")).thenReturn("BTCUSDT");
            when(rs.getInt("maker_fee_bps")).thenReturn(10);
            when(rs.getInt("taker_fee_bps")).thenReturn(10);
            return List.of(rm.mapRow(rs, 0));
        });
        List<Map<String, Object>> fees =
                new AssetWalletService(jdbc, ledger, vip, capital()).tradeFee(userId, "BTCUSDT");
        // VIP5 25% off → 8 bps → 0.0008
        assertEquals("0.0008", fees.get(0).get("makerCommission"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void assetDetailProjectsNetworkFlagsAndOmitsTipWhenDepositOk() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenAnswer(inv -> {
            RowMapper<Map<String, Object>> rm = inv.getArgument(1);
            java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
            when(rs.getString("code")).thenReturn("BTC");
            when(rs.getString("name")).thenReturn("Bitcoin");
            return List.of(rm.mapRow(rs, 0));
        });
        CapitalConfigService capital = capital();
        when(capital.networkLimits("BTC")).thenReturn(limits(true, true, false, ""));
        AssetWalletService svc = new AssetWalletService(jdbc, ledger, vip0(), capital);
        Map<String, Object> detail = svc.assetDetail("BTC");
        Map<String, Object> btc = (Map<String, Object>) detail.get("BTC");
        assertEquals(true, btc.get("depositStatus"));
        assertEquals(true, btc.get("withdrawStatus"));
        assertFalse(btc.containsKey("depositTip"));
        assertEquals("0.0001", btc.get("minWithdrawAmount"));
        assertEquals(0, ((BigDecimal) btc.get("withdrawFee")).compareTo(new BigDecimal("0.0005")));
    }

    @Test
    @SuppressWarnings("unchecked")
    void assetDetailDepositTipWhenSuspended() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenAnswer(inv -> {
            RowMapper<Map<String, Object>> rm = inv.getArgument(1);
            java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
            when(rs.getString("code")).thenReturn("USDT");
            when(rs.getString("name")).thenReturn("Tether");
            return List.of(rm.mapRow(rs, 0));
        });
        CapitalConfigService capital = capital();
        when(capital.networkLimits("USDT"))
                .thenReturn(limits(false, true, false, "Delisted, Deposit Suspended"));
        Map<String, Object> usdt =
                (Map<String, Object>)
                        new AssetWalletService(jdbc, ledger, vip0(), capital).assetDetail("USDT").get("USDT");
        assertEquals(false, usdt.get("depositStatus"));
        assertEquals(true, usdt.get("withdrawStatus"));
        assertEquals("Delisted, Deposit Suspended", usdt.get("depositTip"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void assetDetailBusyDisablesBothAndDefaultTip() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenAnswer(inv -> {
            RowMapper<Map<String, Object>> rm = inv.getArgument(1);
            java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
            when(rs.getString("code")).thenReturn("ETH");
            when(rs.getString("name")).thenReturn("Ethereum");
            return List.of(rm.mapRow(rs, 0));
        });
        CapitalConfigService capital = capital();
        when(capital.networkLimits("ETH")).thenReturn(limits(true, true, true, ""));
        Map<String, Object> eth =
                (Map<String, Object>)
                        new AssetWalletService(jdbc, ledger, vip0(), capital).assetDetail("ETH").get("ETH");
        assertEquals(false, eth.get("depositStatus"));
        assertEquals(false, eth.get("withdrawStatus"));
        assertEquals("Network busy", eth.get("depositTip"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void unknownSymbolRejected() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());
        AssetWalletService svc = new AssetWalletService(jdbc, ledger, vip0(), capital());
        assertThrows(BusinessException.class, () -> svc.tradeFee(UUID.randomUUID(), "NOSYMBOL"));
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

        AssetWalletService svc = new AssetWalletService(jdbc, ledger, vip0(), capital());
        List<Map<String, Object>> rows = svc.getUserAsset(accountId, null, true);
        assertEquals(1, rows.size());
        assertEquals("USDT", rows.get(0).get("asset"));
        assertEquals("10", rows.get(0).get("free"));
        assertEquals("0", rows.get(0).get("withdrawing"));
        assertEquals("0.0001", rows.get(0).get("btcValuation"));
        assertTrue(rows.get(0).containsKey("freeze"));
    }

    @Test
    void getUserAssetProjectsPendingWithdrawing() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        CapitalConfigService capital = capital();
        UUID accountId = UUID.randomUUID();
        when(capital.pendingWithdrawingByCoin(accountId))
                .thenReturn(Map.of("USDT", new BigDecimal("12.5")));
        when(ledger.listBalances(accountId))
                .thenReturn(List.of(new BalanceView("USDT", new BigDecimal("10"), BigDecimal.ZERO)));
        AssetWalletService svc = new AssetWalletService(jdbc, ledger, vip0(), capital);
        List<Map<String, Object>> rows = svc.getUserAsset(accountId, null, false);
        assertEquals(1, rows.size());
        assertEquals("12.5", rows.get(0).get("withdrawing"));
    }

    @Test
    void getUserAssetUnknownAssetRejected() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), any())).thenReturn(null);
        AssetWalletService svc = new AssetWalletService(jdbc, ledger, vip0(), capital());
        assertThrows(
                BusinessException.class,
                () -> svc.getUserAsset(UUID.randomUUID(), "NOSUCH", false));
    }
}
