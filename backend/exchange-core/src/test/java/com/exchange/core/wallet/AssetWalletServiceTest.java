package com.exchange.core.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.exchange.core.common.api.BusinessException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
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
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenAnswer(inv -> {
            RowMapper<Map<String, Object>> rm = inv.getArgument(1);
            java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
            when(rs.getString("symbol")).thenReturn("BTCUSDT");
            when(rs.getInt("maker_fee_bps")).thenReturn(10);
            when(rs.getInt("taker_fee_bps")).thenReturn(10);
            return List.of(rm.mapRow(rs, 0));
        });
        AssetWalletService svc = new AssetWalletService(jdbc);
        List<Map<String, Object>> fees = svc.tradeFee("BTCUSDT");
        assertEquals(1, fees.size());
        assertEquals("0.001", fees.get(0).get("makerCommission"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void assetDetailWithdrawDisabled() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenAnswer(inv -> {
            RowMapper<Map<String, Object>> rm = inv.getArgument(1);
            java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
            when(rs.getString("code")).thenReturn("BTC");
            when(rs.getString("name")).thenReturn("Bitcoin");
            return List.of(rm.mapRow(rs, 0));
        });
        AssetWalletService svc = new AssetWalletService(jdbc);
        Map<String, Object> detail = svc.assetDetail("BTC");
        Map<String, Object> btc = (Map<String, Object>) detail.get("BTC");
        assertFalse((Boolean) btc.get("withdrawStatus"));
        assertEquals(true, btc.get("depositStatus"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void unknownSymbolRejected() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());
        AssetWalletService svc = new AssetWalletService(jdbc);
        assertThrows(BusinessException.class, () -> svc.tradeFee("NOSYMBOL"));
    }
}
