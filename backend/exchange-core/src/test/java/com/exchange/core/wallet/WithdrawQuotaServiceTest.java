package com.exchange.core.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.exchange.core.common.api.BusinessException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;

class WithdrawQuotaServiceTest {

    @Test
    void toUsdUsesStableAndMajorRates() {
        assertEquals(new BigDecimal("100.00000000"), WithdrawQuotaService.toUsd("USDT", new BigDecimal("100")));
        assertEquals(new BigDecimal("65000.00000000"), WithdrawQuotaService.toUsd("BTC", BigDecimal.ONE));
    }

    @Test
    void quotaReturnsDefaultWhenUnused() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(contains("withdraw_quota_usd"), any(ResultSetExtractor.class), eq(userId)))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(true);
                    when(rs.getObject("id")).thenReturn(accountId);
                    when(rs.getBigDecimal("withdraw_quota_usd")).thenReturn(new BigDecimal("10000"));
                    return ex.extractData(rs);
                });
        when(jdbc.query(contains("capital_withdraw_applies"), any(RowMapper.class), eq(userId)))
                .thenReturn(List.of());
        Map<String, Object> q = new WithdrawQuotaService(jdbc).quota(userId);
        assertEquals("10000", q.get("wdQuota"));
        assertEquals("0", q.get("usedWdQuota"));
    }

    @Test
    void assertWithinQuotaRejectsOverLimit() throws Exception {
        UUID userId = UUID.randomUUID();
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(contains("withdraw_quota_usd"), any(ResultSetExtractor.class), eq(userId)))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(true);
                    when(rs.getObject("id")).thenReturn(UUID.randomUUID());
                    when(rs.getBigDecimal("withdraw_quota_usd")).thenReturn(new BigDecimal("100"));
                    return ex.extractData(rs);
                });
        when(jdbc.query(contains("capital_withdraw_applies"), any(RowMapper.class), eq(userId)))
                .thenReturn(List.of(Map.of("coin", "USDT", "amount", new BigDecimal("90"))));
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> new WithdrawQuotaService(jdbc).assertWithinQuota(userId, "USDT", new BigDecimal("20")));
        assertEquals("WITHDRAW_QUOTA_EXCEEDED", ex.getCode());
    }
}
