package com.exchange.core.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.exchange.core.common.api.BusinessException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class CapitalHistoryServiceTest {

    @Test
    void rejectsRangeOver90Days() {
        CapitalHistoryService svc = new CapitalHistoryService(mock(JdbcTemplate.class));
        long end = System.currentTimeMillis();
        long start = end - (91L * 24 * 60 * 60 * 1000);
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> svc.depositHistory(UUID.randomUUID(), null, null, start, end, 0, 100));
        assertEquals("INVALID_TIME_RANGE", ex.getCode());
    }

    @Test
    void nonSuccessDepositStatusReturnsEmpty() {
        CapitalHistoryService svc = new CapitalHistoryService(mock(JdbcTemplate.class));
        assertTrue(svc.depositHistory(UUID.randomUUID(), "USDT", 0, null, null, 0, 10).isEmpty());
    }

    @Test
    void queriesLedgerForDeposits() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), org.mockito.ArgumentMatchers.<RowMapper<?>>any(), any(Object[].class)))
                .thenReturn(List.of());
        CapitalHistoryService svc = new CapitalHistoryService(jdbc);
        assertTrue(svc.depositHistory(UUID.randomUUID(), "USDT", 1, null, null, 0, 10).isEmpty());
    }
}
