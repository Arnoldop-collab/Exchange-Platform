package com.exchange.core.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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

class AccountSapiInfoServiceTest {

    @Test
    void infoDisablesDerivatives() throws Exception {
        UUID userId = UUID.randomUUID();
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(contains("vip_level"), any(ResultSetExtractor.class), eq(userId)))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(true);
                    when(rs.getInt("vip_level")).thenReturn(0);
                    return ex.extractData(rs);
                });
        Map<String, Object> info = new AccountSapiInfoService(jdbc).info(userId);
        assertEquals(0, info.get("vipLevel"));
        assertFalse((Boolean) info.get("isMarginEnabled"));
        assertFalse((Boolean) info.get("isFutureEnabled"));
        assertFalse((Boolean) info.get("isOptionsEnabled"));
        assertFalse((Boolean) info.get("isPortfolioMarginRetailEnabled"));
    }
}
