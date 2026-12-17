package com.exchange.core.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.exchange.core.common.api.BusinessException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;

class ApiTradingStatusServiceTest {

    @Test
    void unlockedStatusContainsThresholds() throws Exception {
        UUID accountId = UUID.randomUUID();
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(
                        org.mockito.ArgumentMatchers.contains("api_trading_locked"),
                        org.mockito.ArgumentMatchers.<ResultSetExtractor<?>>any(),
                        eq(accountId)))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(true);
                    when(rs.getBoolean("api_trading_locked")).thenReturn(false);
                    when(rs.getObject(eq("api_trading_recover_at"), eq(java.time.OffsetDateTime.class)))
                            .thenReturn(null);
                    return ex.extractData(rs);
                });
        when(jdbc.query(
                        org.mockito.ArgumentMatchers.contains("FROM orders"),
                        org.mockito.ArgumentMatchers.<RowMapper<?>>any(),
                        eq(accountId)))
                .thenReturn(List.of());
        ApiTradingStatusService svc = new ApiTradingStatusService(jdbc);
        Map<String, Object> st = svc.status(accountId);
        assertFalse((Boolean) st.get("isLocked"));
        assertEquals(0L, ((Number) st.get("plannedRecoverTime")).longValue());
        @SuppressWarnings("unchecked")
        Map<String, Object> trig = (Map<String, Object>) st.get("triggerCondition");
        assertEquals(ApiTradingStatusService.THRESHOLD_UFR, trig.get("UFR"));
        svc.assertTradingAllowed(accountId);
    }

    @Test
    void lockedRejectsTrading() throws Exception {
        UUID accountId = UUID.randomUUID();
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(
                        org.mockito.ArgumentMatchers.contains("api_trading_locked"),
                        org.mockito.ArgumentMatchers.<ResultSetExtractor<?>>any(),
                        eq(accountId)))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(true);
                    when(rs.getBoolean("api_trading_locked")).thenReturn(true);
                    when(rs.getObject(eq("api_trading_recover_at"), eq(java.time.OffsetDateTime.class)))
                            .thenReturn(null);
                    return ex.extractData(rs);
                });
        ApiTradingStatusService svc = new ApiTradingStatusService(jdbc);
        BusinessException ex = assertThrows(BusinessException.class, () -> svc.assertTradingAllowed(accountId));
        assertEquals("API_TRADE_LOCKED", ex.getCode());
    }
}
