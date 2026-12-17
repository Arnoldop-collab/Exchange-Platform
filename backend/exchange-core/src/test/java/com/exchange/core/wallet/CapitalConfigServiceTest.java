package com.exchange.core.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.service.LedgerService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class CapitalConfigServiceTest {

    @Test
    void synthesizeAddressStable() {
        UUID id = UUID.fromString("11111111-1111-1111-1111-111111111111");
        String a = CapitalConfigService.synthesizeAddress(id, "BTC", "LOCAL");
        String b = CapitalConfigService.synthesizeAddress(id, "BTC", "LOCAL");
        assertEquals(a, b);
        assertTrue(a.startsWith("LOCAL-BTC-"));
    }

    @Test
    void rejectsNonLocalNetwork() {
        CapitalConfigService svc = new CapitalConfigService(mock(JdbcTemplate.class), mock(LedgerService.class));
        BusinessException ex = assertThrows(
                BusinessException.class, () -> svc.depositAddress(UUID.randomUUID(), "BTC", "ETH"));
        assertEquals("UNSUPPORTED_NETWORK", ex.getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    void configGetAllIncludesLocalNetwork() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(any(String.class), any(RowMapper.class))).thenAnswer(inv -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("code", "USDT");
            m.put("name", "Tether USD");
            return List.of(m);
        });
        LedgerService ledger = mock(LedgerService.class);
        when(ledger.listBalances(any())).thenReturn(List.of());
        CapitalConfigService svc = new CapitalConfigService(jdbc, ledger);
        List<Map<String, Object>> rows = svc.configGetAll(UUID.randomUUID());
        assertEquals(1, rows.size());
        assertEquals("USDT", rows.get(0).get("coin"));
        List<Map<String, Object>> nets = (List<Map<String, Object>>) rows.get(0).get("networkList");
        assertEquals("LOCAL", nets.get(0).get("network"));
    }
}
