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
import com.exchange.core.order.service.OrderService.CancelReplaceCommand;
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

@ExtendWith(MockitoExtension.class)
class CancelReplaceValidationTest {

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
    void rejectsOcoLeg() {
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), any(), any())).thenAnswer(inv -> {
            String sql = inv.getArgument(0, String.class);
            if (sql.contains("FROM orders") && sql.contains("account_id")) {
                return ocoOrder();
            }
            return null;
        });

        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> orderService.cancelReplace(new CancelReplaceCommand(
                        userId,
                        accountId,
                        42L,
                        null,
                        "STOP_ON_FAILURE",
                        "BTCUSDT",
                        "BUY",
                        "LIMIT",
                        "GTC",
                        new BigDecimal("50000"),
                        null,
                        new BigDecimal("0.01"),
                        null,
                        "cr-new-1")));

        assertEquals("OCO_CANCEL_REPLACE_UNSUPPORTED", ex.getCode());
    }

    @Test
    void requiresCancelTarget() {
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> orderService.cancelReplace(new CancelReplaceCommand(
                        userId,
                        accountId,
                        null,
                        null,
                        "STOP_ON_FAILURE",
                        "BTCUSDT",
                        "BUY",
                        "LIMIT",
                        "GTC",
                        new BigDecimal("50000"),
                        null,
                        new BigDecimal("0.01"),
                        null,
                        "cr-new-2")));

        assertEquals("CANCEL_TARGET_REQUIRED", ex.getCode());
    }

    private OrderView ocoOrder() {
        return new OrderView(
                42L,
                "oco-leg",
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
                UUID.randomUUID(),
                "LOCAL",
                7L,
                OffsetDateTime.now(),
                OffsetDateTime.now(), false, null);
    }
}
