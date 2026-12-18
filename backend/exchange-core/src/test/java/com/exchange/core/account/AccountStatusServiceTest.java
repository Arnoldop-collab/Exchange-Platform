package com.exchange.core.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;

class AccountStatusServiceTest {

    @Test
    void normalWhenActiveUnlocked() throws Exception {
        UUID userId = UUID.randomUUID();
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(contains("api_trading_locked"), any(ResultSetExtractor.class), eq(userId)))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(true);
                    when(rs.getString("account_status")).thenReturn("ACTIVE");
                    when(rs.getBoolean("api_trading_locked")).thenReturn(false);
                    when(rs.getString("user_status")).thenReturn("ACTIVE");
                    return ex.extractData(rs);
                });
        Map<String, Object> st = new AccountStatusService(jdbc).status(userId);
        assertEquals("Normal", st.get("data"));
    }

    @Test
    void lockWhenApiTradingLocked() throws Exception {
        UUID userId = UUID.randomUUID();
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(contains("api_trading_locked"), any(ResultSetExtractor.class), eq(userId)))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(true);
                    when(rs.getString("account_status")).thenReturn("ACTIVE");
                    when(rs.getBoolean("api_trading_locked")).thenReturn(true);
                    when(rs.getString("user_status")).thenReturn("ACTIVE");
                    return ex.extractData(rs);
                });
        assertEquals("Lock", new AccountStatusService(jdbc).status(userId).get("data"));
    }
}
