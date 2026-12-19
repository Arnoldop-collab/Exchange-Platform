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
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;

class CapitalConfigServiceAddressListTest {

    @Test
    @SuppressWarnings("unchecked")
    void depositAddressListMapsRowsWithIntegerIsDefault() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        UUID accountId = UUID.randomUUID();
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("BTC"))).thenAnswer(inv -> {
            ResultSetExtractor<?> ex = inv.getArgument(1);
            java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
            when(rs.next()).thenReturn(true);
            return ex.extractData(rs);
        });
        when(jdbc.query(anyString(), any(RowMapper.class), eq(accountId), eq("LOCAL"), eq("BTC")))
                .thenAnswer(inv -> {
                    RowMapper<Map<String, Object>> rm = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.getString("asset_code")).thenReturn("BTC");
                    when(rs.getString("network")).thenReturn("LOCAL");
                    when(rs.getString("address")).thenReturn("LOCAL-BTC-abc");
                    when(rs.getString("address_tag")).thenReturn("");
                    return List.of(rm.mapRow(rs, 0));
                });
        CapitalConfigService svc = new CapitalConfigService(jdbc, ledger);
        List<Map<String, Object>> list = svc.depositAddressList(accountId, "BTC", null, false);
        assertEquals(1, list.size());
        assertEquals("BTC", list.get(0).get("coin"));
        assertEquals("LOCAL-BTC-abc", list.get(0).get("address"));
        assertEquals(1, list.get(0).get("isDefault"));
        assertEquals(
                CapitalConfigService.localDepositUrl("BTC", "LOCAL-BTC-abc"), list.get(0).get("url"));
    }

    @Test
    void depositAddressListRequiresCoin() {
        CapitalConfigService svc = new CapitalConfigService(mock(JdbcTemplate.class), mock(LedgerService.class));
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> svc.depositAddressList(UUID.randomUUID(), null, null, false));
        assertEquals("COIN_REQUIRED", ex.getCode());
    }

    @Test
    void depositAddressListRejectsNonLocalNetwork() {
        CapitalConfigService svc = new CapitalConfigService(mock(JdbcTemplate.class), mock(LedgerService.class));
        assertThrows(
                BusinessException.class,
                () -> svc.depositAddressList(UUID.randomUUID(), "BTC", "ETH", false));
    }
}
