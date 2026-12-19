package com.exchange.core.market;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.contains;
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

class OpenSymbolListServiceTest {

    @Test
    void scheduleRejectsUnknownSymbol() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(contains("FROM symbols"), any(ResultSetExtractor.class), eq("NOSUCH")))
                .thenReturn(null);
        OpenSymbolListService svc = new OpenSymbolListService(jdbc);
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> svc.schedule(System.currentTimeMillis() + 60_000, List.of("NOSUCH")));
        assertEquals("SYMBOL_NOT_FOUND", ex.getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    void dueScheduleSetsTrading() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        long due = System.currentTimeMillis() - 1000;

        when(jdbc.query(contains("FROM symbols"), any(ResultSetExtractor.class), eq("ETHUSDT")))
                .thenReturn(1);
        when(jdbc.update(contains("INSERT INTO spot_open_schedules"), any(), anyLong())).thenReturn(1);
        when(jdbc.update(contains("INSERT INTO spot_open_schedule_symbols"), any(), eq("ETHUSDT")))
                .thenReturn(1);
        when(jdbc.update(eq("UPDATE symbols SET status = 'PRE_TRADING' WHERE symbol = ?"), eq("ETHUSDT")))
                .thenReturn(1);
        when(jdbc.update(eq("UPDATE symbols SET status = 'TRADING' WHERE symbol = ?"), eq("ETHUSDT")))
                .thenReturn(1);
        when(jdbc.update(contains("SET applied = TRUE"), any(UUID.class))).thenReturn(1);

        OpenSymbolListService svc = new OpenSymbolListService(jdbc);
        Map<String, Object> out = svc.schedule(due, List.of("ETHUSDT"));
        assertTrue((Boolean) out.get("applied"));
        assertEquals(List.of("ETHUSDT"), out.get("symbols"));
        verify(jdbc).update(eq("UPDATE symbols SET status = 'TRADING' WHERE symbol = ?"), eq("ETHUSDT"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void listReturnsOnlyPending() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID id = UUID.randomUUID();
        long openTime = System.currentTimeMillis() + 60_000;

        when(jdbc.query(contains("applied = FALSE AND open_time_ms"), any(RowMapper.class), anyLong()))
                .thenReturn(List.of());
        when(jdbc.query(contains("FROM spot_open_schedules"), any(RowMapper.class)))
                .thenReturn(List.of(Map.of("id", id, "openTime", openTime)));
        when(jdbc.query(contains("FROM spot_open_schedule_symbols"), any(RowMapper.class), eq(id)))
                .thenReturn(List.of("BTCUSDT"));

        OpenSymbolListService svc = new OpenSymbolListService(jdbc);
        List<Map<String, Object>> out = svc.list();
        assertEquals(1, out.size());
        assertEquals(openTime, out.get(0).get("openTime"));
        assertEquals(List.of("BTCUSDT"), out.get(0).get("symbols"));
    }
}
