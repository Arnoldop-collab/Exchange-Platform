package com.exchange.core.order.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import com.exchange.core.clearing.ClearingService;
import com.exchange.core.common.api.BusinessException;
import com.exchange.core.common.ratelimit.OrderCountLimitService;
import com.exchange.core.ledger.service.LedgerService;
import com.exchange.core.matching.MatchingClient;
import com.exchange.core.userdata.UserDataPublisher;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;

/** Guards Binance-style allOrderList / queryOrderList params without a live DB. */
class OrderListQueryGuardTest {

    @Test
    void queryRequiresId() {
        OrderService svc = newService();
        BusinessException ex =
                assertThrows(BusinessException.class, () -> svc.queryOrderList(UUID.randomUUID(), null, null));
        assertEquals("ORDER_LIST_ID_REQUIRED", ex.getCode());
    }

    @Test
    void allOrderListRejectsFromIdWithTime() {
        OrderService svc = newService();
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> svc.allOrderLists(UUID.randomUUID(), 1L, 100L, 200L, 10));
        assertEquals("INVALID_PARAMS", ex.getCode());
    }

    @Test
    void allOrderListRejectsWindowOver24h() {
        OrderService svc = newService();
        long start = 1_000L;
        long end = start + 25L * 60 * 60 * 1000;
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> svc.allOrderLists(UUID.randomUUID(), null, start, end, 10));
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
                new OrderCountLimitService(), mock(MyFiltersService.class), mock(com.exchange.core.account.ApiTradingStatusService.class));
    }
}
