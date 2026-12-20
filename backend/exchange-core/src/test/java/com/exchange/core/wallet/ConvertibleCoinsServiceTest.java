package com.exchange.core.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.exchange.core.common.api.BusinessException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;

class ConvertibleCoinsServiceTest {

    @Test
    @SuppressWarnings("unchecked")
    void queryDefaultsEmpty() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID userId = UUID.randomUUID();
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(userId))).thenReturn(1);
        when(jdbc.query(anyString(), any(RowMapper.class), eq(userId))).thenReturn(List.of());
        ConvertibleCoinsService svc = new ConvertibleCoinsService(jdbc);
        Map<String, Object> out = svc.query(userId);
        assertFalse((Boolean) out.get("convertEnabled"));
        assertEquals(List.of(), out.get("coins"));
        Map<String, Object> rates = (Map<String, Object>) out.get("exchangeRates");
        assertEquals("1", rates.get("USDC"));
        assertEquals("1", rates.get("TUSD"));
        assertEquals("1", rates.get("USDP"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void queryListsEnabledCoins() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID userId = UUID.randomUUID();
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(userId))).thenReturn(1);
        when(jdbc.query(anyString(), any(RowMapper.class), eq(userId))).thenReturn(List.of("USDC", "TUSD"));
        ConvertibleCoinsService svc = new ConvertibleCoinsService(jdbc);
        Map<String, Object> out = svc.query(userId);
        assertTrue((Boolean) out.get("convertEnabled"));
        assertEquals(List.of("USDC", "TUSD"), out.get("coins"));
    }

    @Test
    void switchRejectsInvalidCoin() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID userId = UUID.randomUUID();
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(userId))).thenReturn(1);
        ConvertibleCoinsService svc = new ConvertibleCoinsService(jdbc);
        BusinessException ex =
                assertThrows(BusinessException.class, () -> svc.switchCoin(userId, "USDT", true));
        assertEquals("INVALID_COIN", ex.getCode());
    }

    @Test
    void switchEnableUpserts() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID userId = UUID.randomUUID();
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(userId))).thenReturn(1);
        when(jdbc.update(anyString(), eq(userId), eq("USDC"))).thenReturn(1);
        ConvertibleCoinsService svc = new ConvertibleCoinsService(jdbc);
        Map<String, Object> out = svc.switchCoin(userId, "usdc", true);
        assertTrue(out.isEmpty());
        verify(jdbc).update(anyString(), eq(userId), eq("USDC"));
    }
}
