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
import com.exchange.core.order.service.OrderService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;

class DelistScheduleServiceTest {

    @Test
    void scheduleRejectsUnknownSymbol() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(contains("FROM symbols"), any(ResultSetExtractor.class), eq("NOSUCH")))
                .thenReturn(null);
        DelistScheduleService svc = new DelistScheduleService(jdbc, mock(OrderService.class));
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> svc.schedule(System.currentTimeMillis() + 60_000, List.of("NOSUCH")));
        assertEquals("SYMBOL_NOT_FOUND", ex.getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    void dueScheduleSetsBreakAndCancels() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        OrderService orders = mock(OrderService.class);
        UUID scheduleId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        long due = System.currentTimeMillis() - 1000;

        when(jdbc.query(contains("FROM symbols"), any(ResultSetExtractor.class), eq("BTCUSDT")))
                .thenReturn(1);
        when(jdbc.update(contains("INSERT INTO spot_delist_schedules"), any(), anyLong()))
                .thenReturn(1);
        when(jdbc.update(contains("INSERT INTO spot_delist_schedule_symbols"), any(), eq("BTCUSDT")))
                .thenReturn(1);
        when(jdbc.update(eq("UPDATE symbols SET status = 'BREAK' WHERE symbol = ?"), eq("BTCUSDT")))
                .thenReturn(1);
        when(jdbc.query(
                        contains("SELECT DISTINCT o.account_id"),
                        any(RowMapper.class),
                        eq("BTCUSDT")))
                .thenReturn(List.of(Map.of("accountId", accountId, "userId", userId)));
        when(jdbc.update(contains("SET applied = TRUE"), any(UUID.class))).thenReturn(1);
        when(orders.cancelOpenOrders(userId, accountId, "BTCUSDT", null, null)).thenReturn(List.of());

        // After apply, list() loads schedules — stub empty applied path via schedule return only
        DelistScheduleService svc = new DelistScheduleService(jdbc, orders);
        Map<String, Object> out = svc.schedule(due, List.of("BTCUSDT"));
        assertTrue((Boolean) out.get("applied"));
        assertEquals(List.of("BTCUSDT"), out.get("symbols"));
        verify(orders).cancelOpenOrders(userId, accountId, "BTCUSDT", null, null);
        verify(jdbc).update(eq("UPDATE symbols SET status = 'BREAK' WHERE symbol = ?"), eq("BTCUSDT"));
    }
}
