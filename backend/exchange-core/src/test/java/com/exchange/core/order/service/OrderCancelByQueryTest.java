package com.exchange.core.order.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.exchange.core.clearing.ClearingService;
import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.service.LedgerService;
import com.exchange.core.matching.MatchingClient;
import com.exchange.core.order.domain.OrderView;
import com.exchange.core.userdata.UserDataPublisher;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;

/** Binance Spot DELETE /order query-param cancel resolves via query rules first. */
@ExtendWith(MockitoExtension.class)
class OrderCancelByQueryTest {

    @Mock
    JdbcTemplate jdbc;

    @Mock
    LedgerService ledgerService;

    @Mock
    MatchingClient matchingClient;

    @Mock
    ClearingService clearingService;

    @Mock
    SymbolCatalog symbolCatalog;

    @Mock
    UserDataPublisher userDataPublisher;

    @Mock
    ApplicationEventPublisher events;

    OrderService orderService;

    private final UUID userId = UUID.randomUUID();
    private final UUID accountId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        orderService = new OrderService(
                jdbc, ledgerService, matchingClient, clearingService, symbolCatalog, userDataPublisher, events, new com.exchange.core.common.ratelimit.OrderCountLimitService(), mock(MyFiltersService.class), mock(com.exchange.core.account.ApiTradingStatusService.class));
    }

    @Test
    void rejectsMissingIdBeforeCancel() {
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> orderService.cancelByQuery(userId, accountId, "BTCUSDT", null, null));
        assertEquals("ORDER_ID_REQUIRED", ex.getCode());
        verify(matchingClient, never()).cancel(any());
    }

    @SuppressWarnings("unchecked")
    @Test
    void rejectsIdMismatchBeforeCancel() {
        OrderView view = new OrderView(
                9L,
                "cli-a",
                accountId,
                "BTCUSDT",
                "BUY",
                "LIMIT",
                "GTC",
                new BigDecimal("50000"),
                null,
                null,
                null,
                null,
                new BigDecimal("0.01"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                "NEW",
                null,
                "LOCAL",
                null,
                OffsetDateTime.now(),
                OffsetDateTime.now(), false, null);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), any(), any())).thenReturn(view);

        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> orderService.cancelByQuery(userId, accountId, "BTCUSDT", 9L, "cli-other"));
        assertEquals("ORDER_ID_MISMATCH", ex.getCode());
        verify(matchingClient, never()).cancel(any());
    }
}
