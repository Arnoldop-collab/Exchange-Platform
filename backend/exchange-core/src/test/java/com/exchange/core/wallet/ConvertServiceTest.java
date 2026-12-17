package com.exchange.core.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.service.LedgerService;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class ConvertServiceTest {

    @Test
    void parseValidTimeDefaultsTo10s() {
        assertEquals(10_000L, ConvertService.parseValidTimeMs(null));
        assertEquals(10_000L, ConvertService.parseValidTimeMs("10s"));
        assertEquals(30_000L, ConvertService.parseValidTimeMs("30s"));
        assertEquals(60_000L, ConvertService.parseValidTimeMs("1m"));
        assertEquals(120_000L, ConvertService.parseValidTimeMs("2m"));
    }

    @Test
    void parseValidTimeRejectsUnknown() {
        assertThrows(BusinessException.class, () -> ConvertService.parseValidTimeMs("5m"));
    }

    @Test
    void getQuoteRequiresAssets() {
        ConvertService svc = new ConvertService(mock(JdbcTemplate.class), mock(LedgerService.class));
        assertThrows(
                BusinessException.class,
                () -> svc.getQuote(
                        java.util.UUID.randomUUID(),
                        java.util.UUID.randomUUID(),
                        null,
                        "USDT",
                        java.math.BigDecimal.ONE,
                        null,
                        null,
                        null));
    }
}
