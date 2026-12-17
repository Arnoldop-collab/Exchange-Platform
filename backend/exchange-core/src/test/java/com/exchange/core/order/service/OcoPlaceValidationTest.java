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
import com.exchange.core.order.service.OrderService.PlaceOcoCommand;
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

@ExtendWith(MockitoExtension.class)
class OcoPlaceValidationTest {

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
    void rejectsUnsupportedStopLegType() {
        stubAccountAndNoList();

        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> orderService.placeOco(new PlaceOcoCommand(
                        userId,
                        accountId,
                        "BTCUSDT",
                        "SELL",
                        new BigDecimal("0.01"),
                        new BigDecimal("52000"),
                        new BigDecimal("48000"),
                        new BigDecimal("47900"),
                        "MARKET",
                        "oco-bad-type",
                        null,
                        null)));

        assertEquals("UNSUPPORTED_TYPE", ex.getCode());
    }

    @Test
    void rejectsUnsupportedAboveType() {
        stubAccountAndNoList();

        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> orderService.placeOco(new PlaceOcoCommand(
                        userId,
                        accountId,
                        "BTCUSDT",
                        "SELL",
                        new BigDecimal("0.01"),
                        new BigDecimal("52000"),
                        new BigDecimal("48000"),
                        new BigDecimal("47900"),
                        "STOP_LOSS_LIMIT",
                        "oco-bad-above",
                        null,
                        null,
                        "MARKET",
                        "GTC")));

        assertEquals("UNSUPPORTED_TYPE", ex.getCode());
    }

    @Test
    void rejectsMissingStopLimitPrice() {
        stubAccountAndNoList();

        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> orderService.placeOco(new PlaceOcoCommand(
                        userId,
                        accountId,
                        "BTCUSDT",
                        "SELL",
                        new BigDecimal("0.01"),
                        new BigDecimal("52000"),
                        new BigDecimal("48000"),
                        null,
                        "STOP_LOSS_LIMIT",
                        "oco-no-stop-limit",
                        null,
                        null)));

        assertEquals("INVALID_ORDER", ex.getCode());
    }

    @SuppressWarnings("unchecked")
    private void stubAccountAndNoList() {
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), any(), any())).thenAnswer(inv -> {
            String sql = inv.getArgument(0, String.class);
            if (sql.contains("FROM accounts")) {
                return 1;
            }
            // findListByClientOrderId / findByClientOrderId
            return null;
        });
    }
}
