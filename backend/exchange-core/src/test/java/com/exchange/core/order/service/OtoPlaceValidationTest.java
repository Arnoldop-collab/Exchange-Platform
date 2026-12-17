package com.exchange.core.order.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.exchange.core.clearing.ClearingService;
import com.exchange.core.common.api.BusinessException;
import com.exchange.core.common.ratelimit.OrderCountLimitService;
import com.exchange.core.ledger.service.LedgerService;
import com.exchange.core.matching.MatchingClient;
import com.exchange.core.order.domain.OrderStatus;
import com.exchange.core.order.service.OrderService.PlaceOtoCommand;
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
class OtoPlaceValidationTest {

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
                jdbc,
                ledgerService,
                matchingClient,
                clearingService,
                symbolCatalog,
                userDataPublisher,
                events,
                new OrderCountLimitService(), mock(MyFiltersService.class), mock(com.exchange.core.account.ApiTradingStatusService.class));
    }

    @Test
    void rejectsNonLimitWorkingType() {
        stubAccountAndNoList();

        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> orderService.placeOto(new PlaceOtoCommand(
                        userId,
                        accountId,
                        "BTCUSDT",
                        "oto-bad-working",
                        "MARKET",
                        "BUY",
                        new BigDecimal("50000"),
                        new BigDecimal("0.01"),
                        "GTC",
                        null,
                        "LIMIT",
                        "SELL",
                        new BigDecimal("51000"),
                        null,
                        new BigDecimal("0.01"),
                        "GTC",
                        null)));

        assertEquals("UNSUPPORTED_TYPE", ex.getCode());
    }

    @Test
    void rejectsUnsupportedPendingType() {
        stubAccountAndNoList();

        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> orderService.placeOto(new PlaceOtoCommand(
                        userId,
                        accountId,
                        "BTCUSDT",
                        "oto-bad-pending",
                        "LIMIT",
                        "BUY",
                        new BigDecimal("50000"),
                        new BigDecimal("0.01"),
                        "GTC",
                        null,
                        "MARKET",
                        "SELL",
                        null,
                        null,
                        new BigDecimal("0.01"),
                        "IOC",
                        null)));

        assertEquals("UNSUPPORTED_TYPE", ex.getCode());
    }

    @Test
    void rejectsStopPendingWithoutStopPrice() {
        stubAccountAndNoList();

        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> orderService.placeOto(new PlaceOtoCommand(
                        userId,
                        accountId,
                        "BTCUSDT",
                        "oto-no-stop",
                        "LIMIT",
                        "SELL",
                        new BigDecimal("52000"),
                        new BigDecimal("0.01"),
                        "GTC",
                        null,
                        "STOP_LOSS_LIMIT",
                        "SELL",
                        new BigDecimal("47900"),
                        null,
                        new BigDecimal("0.01"),
                        "GTC",
                        null)));

        assertEquals("STOP_PRICE_REQUIRED", ex.getCode());
    }

    @Test
    void pendingNewIsOpenStatus() {
        assertEquals(true, OrderStatus.PENDING_NEW.isOpen());
        assertEquals(true, OrderStatus.PENDING_NEW.canTransitionTo(OrderStatus.NEW));
        assertEquals(true, OrderStatus.PENDING_NEW.canTransitionTo(OrderStatus.PENDING_TRIGGER));
    }

    @SuppressWarnings("unchecked")
    private void stubAccountAndNoList() {
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), any(), any())).thenAnswer(inv -> {
            String sql = inv.getArgument(0, String.class);
            if (sql.contains("FROM accounts")) {
                return 1;
            }
            if (sql.contains("FROM order_lists")) {
                return null;
            }
            return null;
        });
    }
}
