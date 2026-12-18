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
    void vipQuotaMultipliersFollowPublicRatios() {
        assertEquals(1, WithdrawQuotaService.vipQuotaMultiplier(0));
        assertEquals(1, WithdrawQuotaService.vipQuotaMultiplier(3));
        assertEquals(2, WithdrawQuotaService.vipQuotaMultiplier(4));
        assertEquals(3, WithdrawQuotaService.vipQuotaMultiplier(5));
        assertEquals(12, WithdrawQuotaService.vipQuotaMultiplier(9));
        assertEquals(
                new BigDecimal("30000.00000000"),
                WithdrawQuotaService.effectiveQuota(new BigDecimal("10000"), 5));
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
                    when(rs.getInt("vip_level")).thenReturn(0);
                    return ex.extractData(rs);
                });
        when(jdbc.query(contains("capital_withdraw_applies"), any(RowMapper.class), eq(userId)))
                .thenReturn(List.of());
        Map<String, Object> q = new WithdrawQuotaService(jdbc).quota(userId);
        assertEquals("10000", q.get("wdQuota"));
        assertEquals("0", q.get("usedWdQuota"));
        assertEquals(0, q.get("vipLevel"));
    }

    @Test
    void quotaScalesWithVip() throws Exception {
        UUID userId = UUID.randomUUID();
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(contains("withdraw_quota_usd"), any(ResultSetExtractor.class), eq(userId)))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(true);
                    when(rs.getObject("id")).thenReturn(UUID.randomUUID());
                    when(rs.getBigDecimal("withdraw_quota_usd")).thenReturn(new BigDecimal("10000"));
                    when(rs.getInt("vip_level")).thenReturn(5);
                    return ex.extractData(rs);
                });
        when(jdbc.query(contains("capital_withdraw_applies"), any(RowMapper.class), eq(userId)))
                .thenReturn(List.of());
        Map<String, Object> q = new WithdrawQuotaService(jdbc).quota(userId);
        assertEquals("30000", q.get("wdQuota"));
        assertEquals("10000", q.get("baseWdQuota"));
        assertEquals(5, q.get("vipLevel"));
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
                    when(rs.getInt("vip_level")).thenReturn(0);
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
