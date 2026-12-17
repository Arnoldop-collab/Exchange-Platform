package com.exchange.core.order.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import com.exchange.core.clearing.ClearingService;
import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.service.LedgerService;
import com.exchange.core.matching.MatchingClient;
import com.exchange.core.userdata.UserDataPublisher;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;

/** Guards Binance-style 24h window on allOrders without requiring a live DB. */
class AllOrdersQueryGuardTest {

    @Test
    void rejectsInvertedTimeWindow() {
        OrderService svc = newService();
        BusinessException ex =
                assertThrows(
                        BusinessException.class,
                        () -> svc.listHistory(UUID.randomUUID(), "BTCUSDT", null, 200L, 100L, 10));
        assertEquals("INVALID_TIME", ex.getCode());
    }

    @Test
    void rejectsWindowOver24h() {
        OrderService svc = newService();
        long start = 1_000L;
        long end = start + 25L * 60 * 60 * 1000;
        BusinessException ex =
                assertThrows(
                        BusinessException.class,
                        () -> svc.listHistory(UUID.randomUUID(), "BTCUSDT", null, start, end, 10));
        assertEquals("INVALID_TIME", ex.getCode());
    }

    private static OrderService newService() {
        return new OrderService(
                mock(JdbcTemplate.class),
                mock(LedgerService.class),
                mock(MatchingClient.class),
                mock(ClearingService.class),
                mock(SymbolCatalog.class),
                mock(UserDataPublisher.class),
                mock(ApplicationEventPublisher.class),
                new com.exchange.core.common.ratelimit.OrderCountLimitService(), mock(MyFiltersService.class), mock(com.exchange.core.account.ApiTradingStatusService.class));
    }
}
