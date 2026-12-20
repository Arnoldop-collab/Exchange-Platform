package com.exchange.core.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.service.LedgerService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class DustServiceTest {

    @Test
    void dribbletPercentageIsTwoPercent() {
        assertEquals(new BigDecimal("0.02"), DustService.DRIBBLET_PERCENTAGE);
    }

    @Test
    void normalizeAccountTypeDefaultsSpotAndRejectsMargin() {
        assertEquals("SPOT", DustService.normalizeAccountType(null));
        assertEquals("SPOT", DustService.normalizeAccountType("main"));
        assertEquals("FUNDING", DustService.normalizeAccountType("FUNDING"));
        BusinessException margin = assertThrows(
                BusinessException.class, () -> DustService.normalizeAccountType("MARGIN"));
        assertEquals("UNSUPPORTED_ACCOUNT_TYPE", margin.getCode());
        BusinessException bad = assertThrows(
                BusinessException.class, () -> DustService.normalizeAccountType("UMFUTURE"));
        assertEquals("INVALID_ACCOUNT_TYPE", bad.getCode());
    }

    @Test
    void dustTransferRejectsEmptyAssets() {
        DustService svc = new DustService(mock(JdbcTemplate.class), mock(LedgerService.class));
        assertThrows(BusinessException.class, () -> svc.dustTransfer(UUID.randomUUID(), List.of(), null));
    }

    @Test
    void dustTransferRejectsBnb() {
        DustService svc = new DustService(mock(JdbcTemplate.class), mock(LedgerService.class));
        assertThrows(
                BusinessException.class,
                () -> svc.dustTransfer(UUID.randomUUID(), List.of("BNB"), "k1"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void dustBtcComputesFeeAndTotals() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        UUID accountId = UUID.randomUUID();
        when(jdbc.query(anyString(), any(RowMapper.class), eq(accountId), eq("BNB"))).thenAnswer(inv -> {
            RowMapper<Object> rm = inv.getArgument(1);
            java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
            when(rs.getString("asset_code")).thenReturn("USDT");
            when(rs.getString("asset_name")).thenReturn("Tether USD");
            when(rs.getInt("precision_scale")).thenReturn(8);
            when(rs.getBigDecimal("available")).thenReturn(new BigDecimal("10"));
            when(rs.getBigDecimal("to_bnb_rate")).thenReturn(new BigDecimal("0.0015"));
            when(rs.getBigDecimal("to_btc_rate")).thenReturn(new BigDecimal("0.00001"));
            when(rs.getBigDecimal("max_dust_amount")).thenReturn(new BigDecimal("20"));
            return List.of(rm.mapRow(rs, 0));
        });

        DustService svc = new DustService(jdbc, ledger);
        Map<String, Object> preview = svc.dustBtc(accountId);
        assertEquals("0.02", preview.get("dribbletPercentage"));
        List<Map<String, Object>> details = (List<Map<String, Object>>) preview.get("details");
        assertEquals(1, details.size());
        // 10 * 0.0015 = 0.015 BNB; fee 2% = 0.0003; off-exchange = 0.0147
        assertEquals("0.015", details.get(0).get("toBNB"));
        assertEquals("0.0147", details.get(0).get("toBNBOffExchange"));
        assertEquals("0.0003", details.get(0).get("exchange"));
        assertEquals("0.015", preview.get("totalTransferBNB"));
    }

    @Test
    void dustTransferRejectsIneligibleAsset() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        UUID accountId = UUID.randomUUID();
        when(jdbc.query(anyString(), any(RowMapper.class), eq(accountId), eq("BNB"))).thenReturn(List.of());
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object.class))).thenReturn(List.of());
        DustService svc = new DustService(jdbc, ledger);
        assertThrows(
                BusinessException.class,
                () -> svc.dustTransfer(accountId, List.of("USDT"), "idem"));
    }

    @Test
    void normalizeDustConvertTargetRequiresBnbOrBtc() {
        assertEquals("BNB", DustService.normalizeDustConvertTarget("bnb"));
        assertEquals("BTC", DustService.normalizeDustConvertTarget("BTC"));
        BusinessException missing =
                assertThrows(BusinessException.class, () -> DustService.normalizeDustConvertTarget(" "));
        assertEquals("TARGET_ASSET_REQUIRED", missing.getCode());
        BusinessException bad =
                assertThrows(BusinessException.class, () -> DustService.normalizeDustConvertTarget("ETH"));
        assertEquals("UNSUPPORTED_TARGET_ASSET", bad.getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    void queryConvertibleAssetsProjectsTargetFields() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        UUID accountId = UUID.randomUUID();
        when(jdbc.query(anyString(), any(RowMapper.class), eq(accountId), eq("BNB"))).thenAnswer(inv -> {
            RowMapper<Object> rm = inv.getArgument(1);
            java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
            when(rs.getString("asset_code")).thenReturn("USDT");
            when(rs.getString("asset_name")).thenReturn("Tether USD");
            when(rs.getInt("precision_scale")).thenReturn(8);
            when(rs.getBigDecimal("available")).thenReturn(new BigDecimal("10"));
            when(rs.getBigDecimal("to_bnb_rate")).thenReturn(new BigDecimal("0.0015"));
            when(rs.getBigDecimal("to_btc_rate")).thenReturn(new BigDecimal("0.00001"));
            when(rs.getBigDecimal("max_dust_amount")).thenReturn(new BigDecimal("20"));
            return List.of(rm.mapRow(rs, 0));
        });
        Map<String, Object> out = new DustService(jdbc, ledger).queryConvertibleAssets(accountId, "BNB", "SPOT");
        assertEquals("BNB", out.get("targetAsset"));
        assertEquals("0.02", out.get("dribbletPercentage"));
        assertEquals("0.015", out.get("totalTransferTargetAssetAmount"));
        List<Map<String, Object>> details = (List<Map<String, Object>>) out.get("details");
        assertEquals("0.015", details.get(0).get("toTargetAssetAmount"));
        assertEquals("0.0147", details.get(0).get("toTargetAssetOffExchange"));
    }

    @Test
    void dustConvertRejectsNonBnbSettle() {
        DustService svc = new DustService(mock(JdbcTemplate.class), mock(LedgerService.class));
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> svc.dustConvert(UUID.randomUUID(), "USDT", "SPOT", "c1", "BTC"));
        assertEquals("UNSUPPORTED_TARGET_ASSET", ex.getCode());
    }
}
