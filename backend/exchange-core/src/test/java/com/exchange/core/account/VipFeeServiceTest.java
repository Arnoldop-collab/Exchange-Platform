package com.exchange.core.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.exchange.core.common.api.BusinessException;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;

class VipFeeServiceTest {

    @Test
    void discountSchedule() {
        assertEquals(0, VipFeeService.discountPercent(0));
        assertEquals(25, VipFeeService.discountPercent(5));
        assertEquals(50, VipFeeService.discountPercent(9));
        assertEquals(50, VipFeeService.discountPercent(99));
    }

    @Test
    void applyDiscountRoundsHalfUp() {
        // VIP5 = 25% off → 10 bps * 0.75 = 7.5 → 8
        assertEquals(8, VipFeeService.applyDiscount(10, 5));
        assertEquals(10, VipFeeService.applyDiscount(10, 0));
        assertEquals(0, VipFeeService.applyDiscount(0, 9));
    }

    @Test
    void setVipLevelPersists() throws Exception {
        UUID userId = UUID.randomUUID();
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.update(contains("vip_level"), eq(5), eq(userId))).thenReturn(1);
        Map<String, Object> out = new VipFeeService(jdbc).setVipLevel(userId, 5);
        assertEquals(5, out.get("vipLevel"));
        assertEquals(25, out.get("discountPercent"));
    }

    @Test
    void setVipLevelRejectsOutOfRange() {
        VipFeeService svc = new VipFeeService(mock(JdbcTemplate.class));
        assertThrows(BusinessException.class, () -> svc.setVipLevel(UUID.randomUUID(), 10));
    }

    @Test
    void vipLevelReadsAccount() throws Exception {
        UUID userId = UUID.randomUUID();
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(contains("vip_level"), any(ResultSetExtractor.class), eq(userId)))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(true);
                    when(rs.getInt("vip_level")).thenReturn(3);
                    return ex.extractData(rs);
                });
        assertEquals(3, new VipFeeService(jdbc).vipLevel(userId));
    }
}
