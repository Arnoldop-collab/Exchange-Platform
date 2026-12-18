package com.exchange.core.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;

class FastWithdrawSwitchServiceTest {

    @Test
    void statusDefaultsOff() throws Exception {
        UUID userId = UUID.randomUUID();
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(contains("fast_withdraw_enabled"), any(ResultSetExtractor.class), eq(userId)))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(true);
                    when(rs.getBoolean("fast_withdraw_enabled")).thenReturn(false);
                    return ex.extractData(rs);
                });
        Map<String, Object> st = new FastWithdrawSwitchService(jdbc).status(userId);
        assertFalse((Boolean) st.get("fastWithdrawEnabled"));
    }

    @Test
    void enableUpdatesFlag() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(contains("SELECT id FROM accounts"), any(ResultSetExtractor.class), eq(userId)))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(true);
                    when(rs.getObject(1)).thenReturn(accountId);
                    return ex.extractData(rs);
                });
        when(jdbc.update(contains("fast_withdraw_enabled"), eq(true), eq(accountId))).thenReturn(1);
        Map<String, Object> out = new FastWithdrawSwitchService(jdbc).enable(userId);
        assertTrue(out.isEmpty());
        verify(jdbc).update(contains("fast_withdraw_enabled"), eq(true), eq(accountId));
    }

    @Test
    void disableUpdatesFlag() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(contains("SELECT id FROM accounts"), any(ResultSetExtractor.class), eq(userId)))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(true);
                    when(rs.getObject(1)).thenReturn(accountId);
                    return ex.extractData(rs);
                });
        when(jdbc.update(contains("fast_withdraw_enabled"), eq(false), eq(accountId))).thenReturn(1);
        Map<String, Object> out = new FastWithdrawSwitchService(jdbc).disable(userId);
        assertEquals(0, out.size());
        verify(jdbc).update(contains("fast_withdraw_enabled"), eq(false), eq(accountId));
    }
}
