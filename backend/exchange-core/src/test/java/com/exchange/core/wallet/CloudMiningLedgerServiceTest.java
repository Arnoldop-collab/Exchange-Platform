package com.exchange.core.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.service.LedgerService;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class CloudMiningLedgerServiceTest {

    @Test
    void queryRequiresTimeWindow() {
        CloudMiningLedgerService svc =
                new CloudMiningLedgerService(mock(JdbcTemplate.class), mock(LedgerService.class));
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> svc.queryByPage(UUID.randomUUID(), null, 1L, null, null, null, 1, 10));
        assertEquals("TIME_REQUIRED", ex.getCode());
    }

    @Test
    void queryRejectsInclusiveEnd() {
        CloudMiningLedgerService svc =
                new CloudMiningLedgerService(mock(JdbcTemplate.class), mock(LedgerService.class));
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> svc.queryByPage(UUID.randomUUID(), 100L, 100L, null, null, null, 1, 10));
        assertEquals("INVALID_TIME", ex.getCode());
    }

    @Test
    void applyRejectsInvalidType() {
        CloudMiningLedgerService svc =
                new CloudMiningLedgerService(mock(JdbcTemplate.class), mock(LedgerService.class));
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> svc.apply(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "USDT",
                        BigDecimal.ONE,
                        100,
                        "c1"));
        assertEquals("INVALID_TYPE", ex.getCode());
    }
}
