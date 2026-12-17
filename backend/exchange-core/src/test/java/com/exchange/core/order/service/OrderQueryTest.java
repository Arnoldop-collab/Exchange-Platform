package com.exchange.core.order.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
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

/** Binance Spot GET /order query parameter rules. */
@ExtendWith(MockitoExtension.class)
class OrderQueryTest {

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

    private final UUID accountId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        orderService = new OrderService(
                jdbc, ledgerService, matchingClient, clearingService, symbolCatalog, userDataPublisher, events, new com.exchange.core.common.ratelimit.OrderCountLimitService(), mock(MyFiltersService.class), mock(com.exchange.core.account.ApiTradingStatusService.class));
    }

    @Test
    void requiresSymbolAndId() {
        assertEquals(
                "SYMBOL_REQUIRED",
                assertThrows(BusinessException.class, () -> orderService.query(accountId, " ", null, null))
                        .getCode());
        assertEquals(
                "ORDER_ID_REQUIRED",
                assertThrows(
                                BusinessException.class,
                                () -> orderService.query(accountId, "BTCUSDT", null, null))
                        .getCode());
    }

    @SuppressWarnings("unchecked")
    @Test
    void bothIdsMustAgree() {
        OrderView view = sample("BTCUSDT", "cli-a");
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), any(), any())).thenReturn(view);

        assertEquals(
                "ORDER_ID_MISMATCH",
                assertThrows(
                                BusinessException.class,
                                () -> orderService.query(accountId, "BTCUSDT", 1L, "cli-other"))
                        .getCode());

        OrderView ok = orderService.query(accountId, "BTCUSDT", 1L, "cli-a");
        assertEquals("cli-a", ok.clientOrderId());
    }

    @SuppressWarnings("unchecked")
    @Test
    void symbolMustMatch() {
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), any(), any()))
                .thenReturn(sample("ETHUSDT", "cli-a"));
        assertEquals(
                "ORDER_NOT_FOUND",
                assertThrows(
                                BusinessException.class,
                                () -> orderService.query(accountId, "BTCUSDT", 1L, null))
                        .getCode());
    }

    private OrderView sample(String symbol, String clientOrderId) {
        return new OrderView(
                1L,
                clientOrderId,
                accountId,
                symbol,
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
    }
}
