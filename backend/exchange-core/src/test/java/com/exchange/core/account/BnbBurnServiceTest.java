package com.exchange.core.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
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

class BnbBurnServiceTest {

    @Test
    void statusDefaultsOff() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        stubAccountId(jdbc, userId, accountId);
        stubLoad(jdbc, accountId, false, false);
        BnbBurnService svc = new BnbBurnService(jdbc);
        Map<String, Object> st = svc.status(userId);
        assertFalse((Boolean) st.get("spotBNBBurn"));
        assertFalse((Boolean) st.get("interestBNBBurn"));
    }

    @Test
    void toggleRequiresAtLeastOneParam() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        BnbBurnService svc = new BnbBurnService(jdbc);
        BusinessException ex =
                assertThrows(BusinessException.class, () -> svc.toggle(UUID.randomUUID(), null, null));
        assertEquals("PARAM_REQUIRED", ex.getCode());
    }

    @Test
    void toggleSpotOnReflectsStatus() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        stubAccountId(jdbc, userId, accountId);
        when(jdbc.update(contains("spot_bnb_burn"), eq(true), eq(accountId))).thenReturn(1);
        stubLoad(jdbc, accountId, true, false);
        BnbBurnService svc = new BnbBurnService(jdbc);
        Map<String, Object> st = svc.toggle(userId, true, null);
        assertTrue((Boolean) st.get("spotBNBBurn"));
        assertFalse((Boolean) st.get("interestBNBBurn"));
    }

    @Test
    void isSpotBnbBurnReadsFlag() throws Exception {
        UUID userId = UUID.randomUUID();
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(contains("spot_bnb_burn"), any(ResultSetExtractor.class), eq(userId)))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(true);
                    when(rs.getBoolean("spot_bnb_burn")).thenReturn(true);
                    return ex.extractData(rs);
                });
        assertTrue(new BnbBurnService(jdbc).isSpotBnbBurn(userId));
    }

    private static void stubAccountId(JdbcTemplate jdbc, UUID userId, UUID accountId) throws Exception {
        when(jdbc.query(contains("SELECT id FROM accounts"), any(ResultSetExtractor.class), eq(userId)))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(true);
                    when(rs.getObject(1)).thenReturn(accountId);
                    return ex.extractData(rs);
                });
    }

    private static void stubLoad(JdbcTemplate jdbc, UUID accountId, boolean spot, boolean interest)
            throws Exception {
        when(jdbc.query(
                        contains("SELECT spot_bnb_burn, interest_bnb_burn"),
                        any(ResultSetExtractor.class),
                        eq(accountId)))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(true);
                    when(rs.getBoolean("spot_bnb_burn")).thenReturn(spot);
                    when(rs.getBoolean("interest_bnb_burn")).thenReturn(interest);
                    return ex.extractData(rs);
                });
    }
}
