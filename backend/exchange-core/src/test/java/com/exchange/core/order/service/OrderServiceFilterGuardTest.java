package com.exchange.core.order.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.exchange.core.clearing.ClearingService;
import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.service.LedgerService;
import com.exchange.core.matching.MatchingClient;
import com.exchange.core.order.filter.SymbolRules;
import com.exchange.core.order.service.OrderService.PlaceOrderCommand;
import com.exchange.core.userdata.UserDataPublisher;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;

/**
 * Proves filter rejection happens before ledger reserve (no frozen funds on bad tick/step/notional).
 */
@ExtendWith(MockitoExtension.class)
class OrderServiceFilterGuardTest {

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

    private static final SymbolRules BTCUSDT = new SymbolRules(
            "BTCUSDT",
            "BTC",
            "USDT",
            2,
            6,
            new BigDecimal("0.01"),
            new BigDecimal("0.000001"),
            new BigDecimal("0.00001"),
            new BigDecimal("5"),
            "TRADING",
            10,
            10,
            new BigDecimal("5"),
            new BigDecimal("0.2"),
            200,
            5,
            0);

    @BeforeEach
    void setUp() {
        orderService = new OrderService(
                jdbc, ledgerService, matchingClient, clearingService, symbolCatalog, userDataPublisher, events, new com.exchange.core.common.ratelimit.OrderCountLimitService(), mock(MyFiltersService.class), mock(com.exchange.core.account.ApiTradingStatusService.class));
    }

    @Test
    void illegalTickDoesNotReserve() {
        stubAccountOk();
        when(symbolCatalog.requireTrading("BTCUSDT")).thenReturn(BTCUSDT);

        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> orderService.place(new PlaceOrderCommand(
                        userId,
                        accountId,
                        "BTCUSDT",
                        "BUY",
                        "LIMIT",
                        "GTC",
                        new BigDecimal("50000.001"),
                        null,
                        new BigDecimal("0.01"),
                        null,
                        "cli-bad-tick",
                        null,
                        null)));

        assertEquals("PRICE_FILTER", ex.getCode());
        verify(ledgerService, never()).reserve(any(), anyString(), any(), anyString(), anyString(), anyString());
    }

    @Test
    void illegalStepDoesNotReserve() {
        stubAccountOk();
        when(symbolCatalog.requireTrading("BTCUSDT")).thenReturn(BTCUSDT);

        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> orderService.place(new PlaceOrderCommand(
                        userId,
                        accountId,
                        "BTCUSDT",
                        "BUY",
                        "LIMIT",
                        "GTC",
                        new BigDecimal("50000"),
                        null,
                        new BigDecimal("0.0000005"),
                        null,
                        "cli-bad-step",
                        null,
                        null)));

        assertEquals("LOT_SIZE", ex.getCode());
        verify(ledgerService, never()).reserve(any(), anyString(), any(), anyString(), anyString(), anyString());
    }

    @Test
    void minNotionalDoesNotReserve() {
        stubAccountOk();
        when(symbolCatalog.requireTrading("BTCUSDT")).thenReturn(BTCUSDT);

        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> orderService.place(new PlaceOrderCommand(
                        userId,
                        accountId,
                        "BTCUSDT",
                        "BUY",
                        "LIMIT",
                        "GTC",
                        new BigDecimal("0.01"),
                        null,
                        new BigDecimal("0.01"),
                        null,
                        "cli-bad-notional",
                        null,
                        null)));

        assertEquals("MIN_NOTIONAL", ex.getCode());
        verify(ledgerService, never()).reserve(any(), anyString(), any(), anyString(), anyString(), anyString());
    }

    @SuppressWarnings("unchecked")
    private void stubAccountOk() {
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), any(), any())).thenAnswer(inv -> {
            String sql = inv.getArgument(0, String.class);
            if (sql.contains("FROM accounts")) {
                return 1;
            }
            // findByClientOrderId: no prior order
            return null;
        });
        when(jdbc.queryForObject(anyString(), eq(Integer.class), any(), any())).thenReturn(0);
    }
}
