package com.exchange.core.order.service;

import com.exchange.core.account.ApiTradingStatusService;
import com.exchange.core.clearing.ClearingService;
import com.exchange.core.common.api.BusinessException;
import com.exchange.core.common.ratelimit.OrderCountLimitService;
import com.exchange.core.ledger.LedgerModels.ReservationResult;
import com.exchange.core.ledger.service.LedgerService;
import com.exchange.core.market.BookChangedEvent;
import com.exchange.core.matching.MatchingClient;
import com.exchange.core.matching.MatchingClient.MatchResultDto;
import com.exchange.core.matching.MatchingClient.TradeDto;
import com.exchange.core.order.domain.CancelReplaceView;
import com.exchange.core.order.domain.OcoOrderListView;
import com.exchange.core.order.domain.OpenOrderSide;
import com.exchange.core.order.domain.OpenOrderType;
import com.exchange.core.order.domain.OrderStatus;
import com.exchange.core.order.domain.SelfTradePreventionMode;
import com.exchange.core.order.domain.OrderTerminalEvent;
import com.exchange.core.order.domain.OrderAmendmentView;
import com.exchange.core.order.domain.OrderView;
import com.exchange.core.order.domain.StopTriggerRules;
import com.exchange.core.order.domain.TrailingStopRules;
import com.exchange.core.order.domain.AmendRules;
import com.exchange.core.order.domain.GtdRules;
import com.exchange.core.order.domain.IcebergRules;
import com.exchange.core.order.domain.MaxAssetRules;
import com.exchange.core.market.AvgPrice;
import com.exchange.core.order.filter.OpenOrderLimits;
import com.exchange.core.order.filter.PercentPriceReference;
import com.exchange.core.order.filter.PreTradeFilters;
import com.exchange.core.order.filter.SymbolRules;
import com.exchange.core.userdata.UserDataPublisher;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {

    private final JdbcTemplate jdbc;
    private final LedgerService ledgerService;
    private final MatchingClient matchingClient;
    private final ClearingService clearingService;
    private final SymbolCatalog symbolCatalog;
    private final UserDataPublisher userDataPublisher;
    private final ApplicationEventPublisher events;
    private final OrderCountLimitService orderCountLimitService;
    private final MyFiltersService myFiltersService;
    private final ApiTradingStatusService apiTradingStatusService;

    public OrderService(
            JdbcTemplate jdbc,
            LedgerService ledgerService,
            MatchingClient matchingClient,
            ClearingService clearingService,
            SymbolCatalog symbolCatalog,
            UserDataPublisher userDataPublisher,
            ApplicationEventPublisher events,
            OrderCountLimitService orderCountLimitService,
            MyFiltersService myFiltersService,
            ApiTradingStatusService apiTradingStatusService) {
        this.jdbc = jdbc;
        this.ledgerService = ledgerService;
        this.matchingClient = matchingClient;
        this.clearingService = clearingService;
        this.symbolCatalog = symbolCatalog;
        this.userDataPublisher = userDataPublisher;
        this.events = events;
        this.orderCountLimitService = orderCountLimitService;
        this.myFiltersService = myFiltersService;
        this.apiTradingStatusService = apiTradingStatusService;
    }

    public record PlaceOrderCommand(
            UUID userId,
            UUID accountId,
            String symbol,
            String side,
            String type,
            String tif,
            BigDecimal price,
            BigDecimal stopPrice,
            BigDecimal quantity,
            BigDecimal quoteOrderQty,
            String clientOrderId,
            Long orderListId,
            String selfTradePreventionMode,
            Long trailingDelta,
            BigDecimal icebergQty,
            Long goodTillDate,
            boolean deferredPlacement) {
        /** Convenience: immediate placement, no trailing/iceberg/GTD. */
        public PlaceOrderCommand(
                UUID userId,
                UUID accountId,
                String symbol,
                String side,
                String type,
                String tif,
                BigDecimal price,
                BigDecimal stopPrice,
                BigDecimal quantity,
                BigDecimal quoteOrderQty,
                String clientOrderId,
                Long orderListId,
                String selfTradePreventionMode) {
            this(
                    userId,
                    accountId,
                    symbol,
                    side,
                    type,
                    tif,
                    price,
                    stopPrice,
                    quantity,
                    quoteOrderQty,
                    clientOrderId,
                    orderListId,
                    selfTradePreventionMode,
                    null,
                    null,
                    null,
                    false);
        }

        /** Convenience: deferred OTO/OTOCO pending without trailing/iceberg/GTD. */
        public PlaceOrderCommand(
                UUID userId,
                UUID accountId,
                String symbol,
                String side,
                String type,
                String tif,
                BigDecimal price,
                BigDecimal stopPrice,
                BigDecimal quantity,
                BigDecimal quoteOrderQty,
                String clientOrderId,
                Long orderListId,
                String selfTradePreventionMode,
                boolean deferredPlacement) {
            this(
                    userId,
                    accountId,
                    symbol,
                    side,
                    type,
                    tif,
                    price,
                    stopPrice,
                    quantity,
                    quoteOrderQty,
                    clientOrderId,
                    orderListId,
                    selfTradePreventionMode,
                    null,
                    null,
                    null,
                    deferredPlacement);
        }

        /** Convenience: trailing without iceberg/GTD. */
        public PlaceOrderCommand(
                UUID userId,
                UUID accountId,
                String symbol,
                String side,
                String type,
                String tif,
                BigDecimal price,
                BigDecimal stopPrice,
                BigDecimal quantity,
                BigDecimal quoteOrderQty,
                String clientOrderId,
                Long orderListId,
                String selfTradePreventionMode,
                Long trailingDelta,
                boolean deferredPlacement) {
            this(
                    userId,
                    accountId,
                    symbol,
                    side,
                    type,
                    tif,
                    price,
                    stopPrice,
                    quantity,
                    quoteOrderQty,
                    clientOrderId,
                    orderListId,
                    selfTradePreventionMode,
                    trailingDelta,
                    null,
                    null,
                    deferredPlacement);
        }

        /** Convenience: trailing/iceberg without explicit GTD. */
        public PlaceOrderCommand(
                UUID userId,
                UUID accountId,
                String symbol,
                String side,
                String type,
                String tif,
                BigDecimal price,
                BigDecimal stopPrice,
                BigDecimal quantity,
                BigDecimal quoteOrderQty,
                String clientOrderId,
                Long orderListId,
                String selfTradePreventionMode,
                Long trailingDelta,
                BigDecimal icebergQty,
                boolean deferredPlacement) {
            this(
                    userId,
                    accountId,
                    symbol,
                    side,
                    type,
                    tif,
                    price,
                    stopPrice,
                    quantity,
                    quoteOrderQty,
                    clientOrderId,
                    orderListId,
                    selfTradePreventionMode,
                    trailingDelta,
                    icebergQty,
                    null,
                    deferredPlacement);
        }
    }

    public record PlaceOtoCommand(
            UUID userId,
            UUID accountId,
            String symbol,
            String listClientOrderId,
            String workingType,
            String workingSide,
            BigDecimal workingPrice,
            BigDecimal workingQuantity,
            String workingTimeInForce,
            String workingClientOrderId,
            String pendingType,
            String pendingSide,
            BigDecimal pendingPrice,
            BigDecimal pendingStopPrice,
            BigDecimal pendingQuantity,
            String pendingTimeInForce,
            String pendingClientOrderId) {}

    /** OPO: same as OTO but pending qty is sized from working BUY fills (no pendingQuantity). */
    public record PlaceOpoCommand(
            UUID userId,
            UUID accountId,
            String symbol,
            String listClientOrderId,
            String workingType,
            String workingSide,
            BigDecimal workingPrice,
            BigDecimal workingQuantity,
            String workingTimeInForce,
            String workingClientOrderId,
            String pendingType,
            String pendingSide,
            BigDecimal pendingPrice,
            BigDecimal pendingStopPrice,
            String pendingTimeInForce,
            String pendingClientOrderId) {}

    /** OPOCO: OTOCO without pendingQuantity; both pending SELLs sized from working BUY fills. */
    public record PlaceOpocoCommand(
            UUID userId,
            UUID accountId,
            String symbol,
            String listClientOrderId,
            String workingType,
            String workingSide,
            BigDecimal workingPrice,
            BigDecimal workingQuantity,
            String workingTimeInForce,
            String workingClientOrderId,
            String pendingSide,
            String pendingAboveType,
            BigDecimal pendingAbovePrice,
            String pendingAboveTimeInForce,
            String pendingAboveClientOrderId,
            String pendingBelowType,
            BigDecimal pendingBelowPrice,
            BigDecimal pendingBelowStopPrice,
            String pendingBelowClientOrderId) {}

    public record PlaceOtocoCommand(
            UUID userId,
            UUID accountId,
            String symbol,
            String listClientOrderId,
            String workingType,
            String workingSide,
            BigDecimal workingPrice,
            BigDecimal workingQuantity,
            String workingTimeInForce,
            String workingClientOrderId,
            String pendingSide,
            BigDecimal pendingQuantity,
            String pendingAboveType,
            BigDecimal pendingAbovePrice,
            String pendingAboveTimeInForce,
            String pendingAboveClientOrderId,
            String pendingBelowType,
            BigDecimal pendingBelowPrice,
            BigDecimal pendingBelowStopPrice,
            String pendingBelowClientOrderId) {}

    public record PlaceOcoCommand(
            UUID userId,
            UUID accountId,
            String symbol,
            String side,
            BigDecimal quantity,
            BigDecimal price,
            BigDecimal stopPrice,
            BigDecimal stopLimitPrice,
            String stopLimitType,
            String listClientOrderId,
            String limitClientOrderId,
            String stopClientOrderId,
            String aboveType,
            String aboveTimeInForce) {
        /** Legacy OCO: LIMIT + stop-limit. */
        public PlaceOcoCommand(
                UUID userId,
                UUID accountId,
                String symbol,
                String side,
                BigDecimal quantity,
                BigDecimal price,
                BigDecimal stopPrice,
                BigDecimal stopLimitPrice,
                String stopLimitType,
                String listClientOrderId,
                String limitClientOrderId,
                String stopClientOrderId) {
            this(
                    userId,
                    accountId,
                    symbol,
                    side,
                    quantity,
                    price,
                    stopPrice,
                    stopLimitPrice,
                    stopLimitType,
                    listClientOrderId,
                    limitClientOrderId,
                    stopClientOrderId,
                    null,
                    null);
        }
    }

    public record CancelReplaceCommand(
            UUID userId,
            UUID accountId,
            Long cancelOrderId,
            String cancelClientOrderId,
            String cancelReplaceMode,
            String symbol,
            String side,
            String type,
            String tif,
            BigDecimal price,
            BigDecimal stopPrice,
            BigDecimal quantity,
            BigDecimal quoteOrderQty,
            String clientOrderId) {}

    public record AmendOrderCommand(
            UUID userId,
            UUID accountId,
            String symbol,
            Long orderId,
            String origClientOrderId,
            BigDecimal price,
            BigDecimal quantity) {}

    public record AmendKeepPriorityCommand(
            UUID userId,
            UUID accountId,
            String symbol,
            Long orderId,
            String origClientOrderId,
            BigDecimal newQty,
            String newClientOrderId) {}

    public record AmendKeepPriorityResult(
            long executionId, long transactTime, String origClientOrderId, OrderView amendedOrder) {}

    /**
     * Binance Spot-style order amend ({@code PUT /api/v3/order}): change price and/or quantity of an
     * open LIMIT/LIMIT_MAKER while keeping the same {@code orderId}. Same-price quantity decrease
     * uses matching keep-priority; other amends re-place (time priority may change).
     */
    @Transactional
    public OrderView amend(AmendOrderCommand cmd) {
        assertAccountOwner(cmd.userId(), cmd.accountId());
        OrderView target = query(cmd.accountId(), cmd.symbol(), cmd.orderId(), cmd.origClientOrderId());
        long orderId = target.orderId();
        Map<String, Object> row = loadOrderForAmend(orderId);
        if (row == null) {
            throw new BusinessException("ORDER_NOT_FOUND", "Order not found", HttpStatus.NOT_FOUND);
        }
        if (!cmd.accountId().equals(row.get("account_id"))) {
            throw new BusinessException("ORDER_FORBIDDEN", "Order does not belong to account", HttpStatus.FORBIDDEN);
        }

        String symbol = ((String) row.get("symbol")).toUpperCase();
        String side = (String) row.get("side");
        String type = (String) row.get("ord_type");
        String tif = (String) row.get("tif");
        String status = (String) row.get("status");
        BigDecimal currentPrice = (BigDecimal) row.get("price");
        BigDecimal currentOrig = (BigDecimal) row.get("orig_qty");
        BigDecimal executed = (BigDecimal) row.get("executed_qty");
        BigDecimal icebergQty = (BigDecimal) row.get("iceberg_qty");
        Long listId = (Long) row.get("order_list_id");
        UUID oldReservation = (UUID) row.get("reservation_id");
        String stpMode = (String) row.get("self_trade_prevention_mode");

        SymbolRules rules = symbolCatalog.requireTrading(symbol);
        BigDecimal ref = percentPriceReference(symbol, side, rules);
        AmendRules.AmendPlan plan = AmendRules.plan(
                rules,
                type,
                tif,
                status,
                currentPrice,
                currentOrig,
                executed,
                icebergQty,
                listId,
                cmd.price(),
                cmd.quantity(),
                ref);

        BigDecimal leaves = plan.leavesQty();
        BigDecimal newPrice = plan.newPrice();
        BigDecimal newOrig = plan.newOrigQty();

        if (oldReservation != null) {
            ledgerService.release(oldReservation, "order-amend-release:" + orderId + ":" + oldReservation);
        }

        int priceScale = rules.priceScale();
        BigDecimal reserveAmount;
        String reserveAsset = "BUY".equals(side) ? rules.quoteAsset() : rules.baseAsset();
        if ("BUY".equals(side)) {
            BigDecimal notional = newPrice.multiply(leaves).setScale(priceScale, RoundingMode.HALF_UP);
            BigDecimal feeBuffer = notional
                    .multiply(BigDecimal.valueOf(rules.takerFeeBps()))
                    .divide(BigDecimal.valueOf(10000), priceScale, RoundingMode.HALF_UP);
            reserveAmount = notional.add(feeBuffer);
        } else {
            reserveAmount = leaves;
        }
        String reserveKey = "order-amend-reserve:" + orderId + ":" + UUID.randomUUID();
        ReservationResult reservation = ledgerService.reserve(
                cmd.accountId(),
                reserveAsset,
                reserveAmount,
                "ORDER",
                String.valueOf(orderId),
                reserveKey);

        jdbc.update(
                """
                UPDATE orders
                SET price = ?, orig_qty = ?, reservation_id = ?, updated_at = NOW()
                WHERE id = ?
                """,
                newPrice,
                newOrig,
                reservation.reservationId(),
                orderId);
        appendEvent(
                orderId,
                plan.keepPriority() ? "AMENDED_KEEP_PRIORITY" : "AMENDED",
                OrderStatus.valueOf(status),
                OrderStatus.valueOf(status),
                "price="
                        + newPrice.toPlainString()
                        + ",origQty="
                        + newOrig.toPlainString()
                        + ",keepPriority="
                        + plan.keepPriority());

        if (plan.keepPriority()) {
            MatchResultDto reduced = matchingClient.amendReduce(
                    new MatchingClient.AmendReduceRequest(symbol, orderId, leaves));
            if (Boolean.TRUE.equals(reduced.canceled()) || !Boolean.TRUE.equals(reduced.resting())) {
                // Order missing on book - fall through to re-place.
                MatchResultDto match = matchingClient.place(new MatchingClient.PlaceRequest(
                        symbol,
                        orderId,
                        cmd.accountId(),
                        side,
                        newPrice,
                        leaves,
                        ("LIMIT_MAKER".equalsIgnoreCase(type) || "GTX".equalsIgnoreCase(tif)) ? "GTX" : tif,
                        "LIMIT",
                        null,
                        stpMode,
                        null));
                return finishAmendAfterMatch(symbol, orderId, cmd.accountId(), reservation.reservationId(), tif, match);
            }
            String clientOrderId = (String) row.get("client_order_id");
            insertAmendment(
                    orderId,
                    cmd.accountId(),
                    symbol,
                    clientOrderId,
                    clientOrderId,
                    currentOrig,
                    newOrig);
            OrderView view = requireOrder(orderId);
            userDataPublisher.publishExecutionReport(view, "NEW", null, null);
            userDataPublisher.publishAccountPosition(cmd.accountId());
            events.publishEvent(new BookChangedEvent(symbol));
            return view;
        }

        matchingClient.cancel(new MatchingClient.CancelRequest(symbol, orderId));
        String matchTif =
                ("LIMIT_MAKER".equalsIgnoreCase(type) || "GTX".equalsIgnoreCase(tif)) ? "GTX" : tif;
        MatchResultDto match = matchingClient.place(new MatchingClient.PlaceRequest(
                symbol,
                orderId,
                cmd.accountId(),
                side,
                newPrice,
                leaves,
                matchTif,
                "LIMIT",
                null,
                stpMode,
                null));
        return finishAmendAfterMatch(symbol, orderId, cmd.accountId(), reservation.reservationId(), tif, match);
    }


    /**
     * Binance Spot {@code PUT /api/v3/order/amend/keepPriority}: reduce quantity in place,
     * preserving matching time priority. Optional {@code newClientOrderId}.
     */
    @Transactional
    public AmendKeepPriorityResult amendKeepPriority(AmendKeepPriorityCommand cmd) {
        assertAccountOwner(cmd.userId(), cmd.accountId());
        OrderView target = query(cmd.accountId(), cmd.symbol(), cmd.orderId(), cmd.origClientOrderId());
        long orderId = target.orderId();
        Map<String, Object> row = loadOrderForAmend(orderId);
        if (row == null) {
            throw new BusinessException("ORDER_NOT_FOUND", "Order not found", HttpStatus.NOT_FOUND);
        }
        if (!cmd.accountId().equals(row.get("account_id"))) {
            throw new BusinessException("ORDER_FORBIDDEN", "Order does not belong to account", HttpStatus.FORBIDDEN);
        }

        String symbol = ((String) row.get("symbol")).toUpperCase();
        String side = (String) row.get("side");
        String type = (String) row.get("ord_type");
        String tif = (String) row.get("tif");
        String status = (String) row.get("status");
        BigDecimal currentPrice = (BigDecimal) row.get("price");
        BigDecimal currentOrig = (BigDecimal) row.get("orig_qty");
        BigDecimal executed = (BigDecimal) row.get("executed_qty");
        BigDecimal icebergQty = (BigDecimal) row.get("iceberg_qty");
        Long listId = (Long) row.get("order_list_id");
        UUID oldReservation = (UUID) row.get("reservation_id");
        String stpMode = (String) row.get("self_trade_prevention_mode");
        String origClientOrderId = (String) row.get("client_order_id");

        SymbolRules rules = symbolCatalog.requireTrading(symbol);
        BigDecimal ref = percentPriceReference(symbol, side, rules);
        AmendRules.AmendPlan plan = AmendRules.planKeepPriority(
                rules,
                type,
                tif,
                status,
                currentPrice,
                currentOrig,
                executed,
                icebergQty,
                listId,
                cmd.newQty(),
                ref);

        BigDecimal leaves = plan.leavesQty();
        BigDecimal newOrig = plan.newOrigQty();
        String newClientOrderId = resolveNewClientOrderId(
                cmd.accountId(), orderId, origClientOrderId, cmd.newClientOrderId());

        if (oldReservation != null) {
            ledgerService.release(oldReservation, "order-amend-kp-release:" + orderId + ":" + oldReservation);
        }

        int priceScale = rules.priceScale();
        BigDecimal reserveAmount;
        String reserveAsset = "BUY".equals(side) ? rules.quoteAsset() : rules.baseAsset();
        if ("BUY".equals(side)) {
            BigDecimal notional = currentPrice.multiply(leaves).setScale(priceScale, RoundingMode.HALF_UP);
            BigDecimal feeBuffer = notional
                    .multiply(BigDecimal.valueOf(rules.takerFeeBps()))
                    .divide(BigDecimal.valueOf(10000), priceScale, RoundingMode.HALF_UP);
            reserveAmount = notional.add(feeBuffer);
        } else {
            reserveAmount = leaves;
        }
        String reserveKey = "order-amend-kp-reserve:" + orderId + ":" + UUID.randomUUID();
        ReservationResult reservation = ledgerService.reserve(
                cmd.accountId(),
                reserveAsset,
                reserveAmount,
                "ORDER",
                String.valueOf(orderId),
                reserveKey);

        jdbc.update(
                """
                UPDATE orders
                SET orig_qty = ?, client_order_id = ?, reservation_id = ?, updated_at = NOW()
                WHERE id = ?
                """,
                newOrig,
                newClientOrderId,
                reservation.reservationId(),
                orderId);
        appendEvent(
                orderId,
                "AMENDED_KEEP_PRIORITY",
                OrderStatus.valueOf(status),
                OrderStatus.valueOf(status),
                "origQty="
                        + newOrig.toPlainString()
                        + ",clientOrderId="
                        + newClientOrderId);

        MatchResultDto reduced = matchingClient.amendReduce(
                new MatchingClient.AmendReduceRequest(symbol, orderId, leaves));
        if (Boolean.TRUE.equals(reduced.canceled()) || !Boolean.TRUE.equals(reduced.resting())) {
            MatchResultDto match = matchingClient.place(new MatchingClient.PlaceRequest(
                    symbol,
                    orderId,
                    cmd.accountId(),
                    side,
                    currentPrice,
                    leaves,
                    ("LIMIT_MAKER".equalsIgnoreCase(type) || "GTX".equalsIgnoreCase(tif)) ? "GTX" : tif,
                    "LIMIT",
                    null,
                    stpMode,
                    null));
            finishAmendAfterMatch(symbol, orderId, cmd.accountId(), reservation.reservationId(), tif, match);
        } else {
            OrderView view = requireOrder(orderId);
            userDataPublisher.publishExecutionReport(view, "NEW", null, null);
            userDataPublisher.publishAccountPosition(cmd.accountId());
            events.publishEvent(new BookChangedEvent(symbol));
        }

        long executionId = insertAmendment(
                orderId,
                cmd.accountId(),
                symbol,
                origClientOrderId,
                newClientOrderId,
                currentOrig,
                newOrig);
        OrderView amended = requireOrder(orderId);
        long transactTime = amended.updatedAt() == null
                ? System.currentTimeMillis()
                : amended.updatedAt().toInstant().toEpochMilli();
        return new AmendKeepPriorityResult(executionId, transactTime, origClientOrderId, amended);
    }

    public List<OrderAmendmentView> listAmendments(
            UUID accountId, String symbol, long orderId, Long fromExecutionId, Integer limit) {
        if (symbol == null || symbol.isBlank()) {
            throw new BusinessException("SYMBOL_REQUIRED", "symbol is required", HttpStatus.BAD_REQUEST);
        }
        String sym = symbol.trim().toUpperCase();
        OrderView order = get(accountId, orderId);
        if (!sym.equalsIgnoreCase(order.symbol())) {
            throw new BusinessException("ORDER_NOT_FOUND", "Order not found", HttpStatus.NOT_FOUND);
        }
        int capped = limit == null ? 500 : Math.min(Math.max(limit, 1), 1000);
        long fromId = fromExecutionId == null ? 0L : fromExecutionId;
        return jdbc.query(
                """
                SELECT id, symbol, order_id, orig_client_order_id, new_client_order_id, orig_qty, new_qty, created_at
                FROM order_amendments
                WHERE account_id = ? AND symbol = ? AND order_id = ? AND id >= ?
                ORDER BY id ASC
                LIMIT ?
                """,
                (rs, rowNum) -> new OrderAmendmentView(
                        rs.getString("symbol"),
                        rs.getLong("order_id"),
                        rs.getLong("id"),
                        rs.getString("orig_client_order_id"),
                        rs.getString("new_client_order_id"),
                        rs.getBigDecimal("orig_qty"),
                        rs.getBigDecimal("new_qty"),
                        rs.getTimestamp("created_at").toInstant().toEpochMilli()),
                accountId,
                sym,
                orderId,
                fromId,
                capped);
    }

    private String resolveNewClientOrderId(
            UUID accountId, long orderId, String currentClientOrderId, String requested) {
        String candidate;
        if (requested == null || requested.isBlank()) {
            candidate = "amend-" + UUID.randomUUID().toString().replace("-", "");
            if (candidate.length() > 64) {
                candidate = candidate.substring(0, 64);
            }
        } else {
            candidate = requested.trim();
            if (candidate.length() > 64) {
                throw new BusinessException(
                        "PARAM_EXCEPTION", "newClientOrderId max length is 64", HttpStatus.BAD_REQUEST);
            }
        }
        if (candidate.equals(currentClientOrderId)) {
            return candidate;
        }
        Integer clash = jdbc.query(
                """
                SELECT 1 FROM orders
                WHERE account_id = ? AND client_order_id = ? AND id <> ?
                """,
                rs -> rs.next() ? 1 : null,
                accountId,
                candidate,
                orderId);
        if (clash != null) {
            throw new BusinessException(
                    "DUP_CLIENT_ORDER_ID", "newClientOrderId already exists", HttpStatus.BAD_REQUEST);
        }
        return candidate;
    }

    private long insertAmendment(
            long orderId,
            UUID accountId,
            String symbol,
            String origClientOrderId,
            String newClientOrderId,
            BigDecimal origQty,
            BigDecimal newQty) {
        return jdbc.queryForObject(
                """
                INSERT INTO order_amendments (
                    order_id, account_id, symbol, orig_client_order_id, new_client_order_id, orig_qty, new_qty)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                RETURNING id
                """,
                Long.class,
                orderId,
                accountId,
                symbol,
                origClientOrderId,
                newClientOrderId,
                origQty,
                newQty);
    }


    private OrderView finishAmendAfterMatch(
            String symbol,
            long orderId,
            UUID accountId,
            UUID reservationId,
            String tif,
            MatchResultDto match) {
        persistPreventedMatches(symbol, match);
        applyExpiredMakersFromStp(match);
        applyStpDecrementsToOpenMakers(match);
        if (match.trades() != null) {
            for (TradeDto trade : match.trades()) {
                clearingService.applyTrade(trade);
            }
        }
        if (Boolean.TRUE.equals(match.expired())) {
            expireRemaining(orderId, reservationId, expireReasonForMatch(match, tif));
        }
        OrderView view = requireOrder(orderId);
        boolean hadTrades = match.trades() != null && !match.trades().isEmpty();
        if (!hadTrades && !"EXPIRED".equals(view.status()) && !"EXPIRED_IN_MATCH".equals(view.status()) && !"CANCELED".equals(view.status())) {
            userDataPublisher.publishExecutionReport(view, "NEW", null, null);
            userDataPublisher.publishAccountPosition(accountId);
            events.publishEvent(new BookChangedEvent(symbol));
        } else if (!hadTrades) {
            userDataPublisher.publishAccountPosition(accountId);
        }
        return view;
    }

    private Map<String, Object> loadOrderForAmend(long orderId) {
        return jdbc.query(
                """
                SELECT id, account_id, client_order_id, symbol, side, ord_type, tif, price, orig_qty, executed_qty,
                       status, reservation_id, order_list_id, iceberg_qty, self_trade_prevention_mode
                FROM orders WHERE id = ? FOR UPDATE
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    Map<String, Object> m = new HashMap<>();
                    m.put("id", rs.getLong("id"));
                    m.put("account_id", rs.getObject("account_id"));
                    m.put("client_order_id", rs.getString("client_order_id"));
                    m.put("symbol", rs.getString("symbol"));
                    m.put("side", rs.getString("side"));
                    m.put("ord_type", rs.getString("ord_type"));
                    m.put("tif", rs.getString("tif"));
                    m.put("price", rs.getBigDecimal("price"));
                    m.put("orig_qty", rs.getBigDecimal("orig_qty"));
                    m.put("executed_qty", rs.getBigDecimal("executed_qty"));
                    m.put("status", rs.getString("status"));
                    m.put("reservation_id", rs.getObject("reservation_id"));
                    Object rawList = rs.getObject("order_list_id");
                    m.put("order_list_id", rawList instanceof Number n ? n.longValue() : null);
                    m.put("iceberg_qty", rs.getBigDecimal("iceberg_qty"));
                    m.put("self_trade_prevention_mode", rs.getString("self_trade_prevention_mode"));
                    return m;
                },
                orderId);
    }

    /**
     * Binance Spot cancel-replace: cancel an open order then place a new one.
     * STOP_ON_FAILURE: cancel must succeed before place.
     * ALLOW_FAILURE: place even when cancel fails.
     */
    @Transactional
    public CancelReplaceView cancelReplace(CancelReplaceCommand cmd) {
        String mode = cmd.cancelReplaceMode() == null || cmd.cancelReplaceMode().isBlank()
                ? "STOP_ON_FAILURE"
                : cmd.cancelReplaceMode().trim().toUpperCase();
        if (!"STOP_ON_FAILURE".equals(mode) && !"ALLOW_FAILURE".equals(mode)) {
            throw new BusinessException(
                    "INVALID_CANCEL_REPLACE_MODE",
                    "cancelReplaceMode must be STOP_ON_FAILURE or ALLOW_FAILURE",
                    HttpStatus.BAD_REQUEST);
        }
        if (cmd.clientOrderId() == null || cmd.clientOrderId().isBlank()) {
            throw new BusinessException(
                    "INVALID_CLIENT_ORDER_ID", "new clientOrderId required", HttpStatus.BAD_REQUEST);
        }

        OrderView target = resolveCancelTarget(cmd.accountId(), cmd.cancelOrderId(), cmd.cancelClientOrderId());
        if (target.orderListIdRaw() != null) {
            throw new BusinessException(
                    "OCO_CANCEL_REPLACE_UNSUPPORTED",
                    "cancelReplace does not support OCO legs; cancel the orderList instead",
                    HttpStatus.BAD_REQUEST);
        }

        OrderView canceled = null;
        boolean cancelOk = false;
        BusinessException cancelError = null;
        try {
            canceled = cancel(cmd.userId(), cmd.accountId(), target.orderId());
            cancelOk = true;
        } catch (BusinessException ex) {
            cancelError = ex;
            if ("STOP_ON_FAILURE".equals(mode)) {
                throw new BusinessException(
                        "CANCEL_REJECTED",
                        "Cancel failed under STOP_ON_FAILURE: " + ex.getMessage(),
                        ex.getStatus() == null ? HttpStatus.CONFLICT : ex.getStatus());
            }
        }

        try {
            OrderView placed = place(new PlaceOrderCommand(
                    cmd.userId(),
                    cmd.accountId(),
                    cmd.symbol(),
                    cmd.side(),
                    cmd.type(),
                    cmd.tif(),
                    cmd.price(),
                    cmd.stopPrice(),
                    cmd.quantity(),
                    cmd.quoteOrderQty(),
                    cmd.clientOrderId(),
                    null,
                    null));
            return new CancelReplaceView(
                    cancelOk ? "SUCCESS" : "FAILURE",
                    canceled,
                    "SUCCESS",
                    placed);
        } catch (BusinessException placeEx) {
            if (cancelOk) {
                throw new BusinessException(
                        "NEW_ORDER_REJECTED",
                        "Cancel succeeded but new order rejected: " + placeEx.getMessage(),
                        placeEx.getStatus() == null ? HttpStatus.BAD_REQUEST : placeEx.getStatus());
            }
            if (cancelError != null) {
                throw cancelError;
            }
            throw placeEx;
        }
    }

    private OrderView resolveCancelTarget(UUID accountId, Long cancelOrderId, String cancelClientOrderId) {
        if (cancelOrderId != null) {
            return get(accountId, cancelOrderId);
        }
        if (cancelClientOrderId != null && !cancelClientOrderId.isBlank()) {
            OrderView view = findByClientOrderId(accountId, cancelClientOrderId.trim());
            if (view == null) {
                throw new BusinessException("ORDER_NOT_FOUND", "Order not found", HttpStatus.NOT_FOUND);
            }
            return view;
        }
        throw new BusinessException(
                "CANCEL_TARGET_REQUIRED",
                "cancelOrderId or cancelClientOrderId required",
                HttpStatus.BAD_REQUEST);
    }

    record PreparedPlace(
            String side,
            String type,
            String tif,
            String stpMode,
            boolean market,
            boolean stopOrder,
            BigDecimal price,
            BigDecimal stopPrice,
            Long trailingDelta,
            BigDecimal icebergQty,
            Long goodTillDate,
            BigDecimal qty,
            BigDecimal quoteOrderQty,
            String reserveAsset,
            BigDecimal reserveAmount) {}

    /**
     * Shared pre-trade validation for place and order/test (filters, limits, reserves sizing).
     * Does not touch ledger or orders table.
     */
    PreparedPlace prepareValidatedOrder(PlaceOrderCommand cmd) {
        assertAccountOwner(cmd.userId(), cmd.accountId());
        apiTradingStatusService.assertTradingAllowed(cmd.accountId());
        SymbolRules rules = symbolCatalog.requireTrading(cmd.symbol());
        String stpMode = SelfTradePreventionMode.normalizeOptional(cmd.selfTradePreventionMode());
        String side = cmd.side().toUpperCase();
        String type = cmd.type().toUpperCase();
        boolean market = "MARKET".equals(type);
        boolean limitMaker = "LIMIT_MAKER".equals(type);
        boolean stopLimit = StopTriggerRules.isStopLimitType(type);
        boolean stopMarket = StopTriggerRules.isStopMarketType(type);
        boolean stopOrder = stopLimit || stopMarket;
        if (!"BUY".equals(side) && !"SELL".equals(side)) {
            throw new BusinessException("INVALID_SIDE", "side must be BUY or SELL", HttpStatus.BAD_REQUEST);
        }
        if (!"LIMIT".equals(type) && !limitMaker && !market && !stopOrder) {
            throw new BusinessException(
                    "UNSUPPORTED_TYPE",
                    "Supported types: LIMIT, LIMIT_MAKER, MARKET, STOP_LOSS, TAKE_PROFIT, STOP_LOSS_LIMIT, TAKE_PROFIT_LIMIT",
                    HttpStatus.BAD_REQUEST);
        }
        // MARKET that does not rest does not consume MAX_NUM_ORDERS; stops always do.
        // Deferred OTO pending still reserves an open slot (PENDING_NEW).
        int additionalOpen = market && !stopOrder ? 0 : 1;
        int additionalAlgo = stopOrder ? 1 : 0;
        assertOpenOrderLimits(cmd.accountId(), cmd.symbol().toUpperCase(), rules, additionalOpen, additionalAlgo);

        // Binance Spot: MARKET/stop-market -> IOC; LIMIT_MAKER -> GTX; stop-limits GTC until triggered.
        String tif;
        if (market || stopMarket) {
            tif = "IOC";
        } else if (limitMaker) {
            tif = "GTX";
        } else {
            tif = cmd.tif() == null ? "GTC" : cmd.tif().toUpperCase();
        }
        if (stopLimit && !"GTC".equals(tif)) {
            throw new BusinessException(
                    "UNSUPPORTED_TIF", "Stop-limit orders support GTC only in LOCAL", HttpStatus.BAD_REQUEST);
        }
        if (!market
                && !stopOrder
                && !"GTC".equals(tif)
                && !"IOC".equals(tif)
                && !"FOK".equals(tif)
                && !"GTX".equals(tif)
                && !"GTD".equals(tif)) {
            throw new BusinessException(
                    "UNSUPPORTED_TIF",
                    "Supported timeInForce: GTC, IOC, FOK, GTX, GTD",
                    HttpStatus.BAD_REQUEST);
        }

        BigDecimal price;
        BigDecimal stopPrice = null;
        Long trailingDelta = null;
        BigDecimal qty;
        BigDecimal reserveAmount;
        String reserveAsset = "BUY".equals(side) ? rules.quoteAsset() : rules.baseAsset();
        int priceScale = rules.priceScale();

        if (cmd.trailingDelta() != null) {
            if (!stopOrder) {
                throw new BusinessException(
                        "TRAILING_DELTA",
                        "trailingDelta only valid on STOP_LOSS / TAKE_PROFIT order types",
                        HttpStatus.BAD_REQUEST);
            }
            TrailingStopRules.validateTrailingDelta(type, side, cmd.trailingDelta());
            trailingDelta = cmd.trailingDelta();
        }

        boolean marketByQuote =
                market && cmd.quoteOrderQty() != null && cmd.quoteOrderQty().signum() > 0;
        if (market && marketByQuote && cmd.quantity() != null && cmd.quantity().signum() > 0) {
            throw new BusinessException(
                    "INVALID_ORDER", "MARKET: use quantity or quoteOrderQty, not both", HttpStatus.BAD_REQUEST);
        }
        if (market && !marketByQuote && (cmd.quantity() == null || cmd.quantity().signum() <= 0)) {
            throw new BusinessException(
                    "INVALID_ORDER", "MARKET requires quantity or quoteOrderQty", HttpStatus.BAD_REQUEST);
        }
        BigDecimal quoteOrderQty = null;

        // Filters on raw input first (reject illegal tick/step), then canonicalize.
        if (market || stopMarket) {
            price = null;
            if (stopMarket) {
                if (marketByQuote) {
                    throw new BusinessException(
                            "UNSUPPORTED_QUOTE_ORDER",
                            "Stop-market orders use quantity only in LOCAL",
                            HttpStatus.BAD_REQUEST);
                }
                boolean hasStop = cmd.stopPrice() != null && cmd.stopPrice().signum() > 0;
                if (!hasStop && trailingDelta == null) {
                    throw new BusinessException(
                            "STOP_PRICE_REQUIRED",
                            "stopPrice or trailingDelta required",
                            HttpStatus.BAD_REQUEST);
                }
                if (hasStop) {
                    try {
                        stopPrice = PreTradeFilters.canonicalPrice(rules, cmd.stopPrice());
                    } catch (ArithmeticException ex) {
                        throw new BusinessException(
                                "FILTER_FAILURE",
                                "stopPrice scale incompatible with symbol rules",
                                HttpStatus.BAD_REQUEST);
                    }
                }
            }
            BigDecimal ref = referencePrice(cmd.symbol().toUpperCase(), side);
            if (marketByQuote) {
                quoteOrderQty = cmd.quoteOrderQty().setScale(priceScale, RoundingMode.HALF_UP);
                if (quoteOrderQty.compareTo(rules.minNotional()) < 0) {
                    throw new BusinessException("MIN_NOTIONAL", "quoteOrderQty below minNotional", HttpStatus.BAD_REQUEST);
                }
                qty = estimateBaseFromQuote(cmd.symbol().toUpperCase(), quoteOrderQty, rules, side);
                if (qty.signum() <= 0) {
                    throw new BusinessException(
                            "NO_LIQUIDITY",
                            "No opposing book for quoteOrderQty MARKET",
                            HttpStatus.BAD_REQUEST);
                }
                PreTradeFilters.validateMarket(rules, qty, ref);
                if ("BUY".equals(side)) {
                    BigDecimal feeBuffer = quoteOrderQty
                            .multiply(BigDecimal.valueOf(rules.takerFeeBps()))
                            .divide(BigDecimal.valueOf(10000), priceScale, RoundingMode.HALF_UP);
                    reserveAmount = quoteOrderQty.add(feeBuffer);
                } else {
                    // SELL freezes base; pad estimate for adverse walk / fee on quote proceeds.
                    BigDecimal slip = qty.multiply(new BigDecimal("0.05")).setScale(rules.qtyScale(), RoundingMode.HALF_UP);
                    reserveAmount = qty.add(slip.max(rules.minQty()));
                }
            } else {
                PreTradeFilters.validateMarket(rules, cmd.quantity(), ref);
                try {
                    qty = PreTradeFilters.canonicalQty(rules, cmd.quantity());
                } catch (ArithmeticException ex) {
                    throw new BusinessException(
                            "FILTER_FAILURE", "qty scale incompatible with symbol rules", HttpStatus.BAD_REQUEST);
                }
                if ("BUY".equals(side)) {
                    BigDecimal quoteEstimate = estimateBuyQuote(cmd.symbol().toUpperCase(), qty, priceScale);
                    BigDecimal feeBuffer = quoteEstimate
                            .multiply(BigDecimal.valueOf(rules.takerFeeBps()))
                            .divide(BigDecimal.valueOf(10000), priceScale, RoundingMode.HALF_UP);
                    BigDecimal slip =
                            quoteEstimate.multiply(new BigDecimal("0.05")).setScale(priceScale, RoundingMode.HALF_UP);
                    reserveAmount = quoteEstimate.add(feeBuffer).add(slip);
                } else {
                    reserveAmount = qty;
                }
            }
        } else {
            // LIMIT or stop-limit: require limit price (+ stopPrice for conditional).
            BigDecimal percentRef = percentPriceReference(cmd.symbol().toUpperCase(), side, rules);
            PreTradeFilters.validateLimit(rules, cmd.price(), cmd.quantity(), percentRef);
            try {
                price = PreTradeFilters.canonicalPrice(rules, cmd.price());
                qty = PreTradeFilters.canonicalQty(rules, cmd.quantity());
            } catch (ArithmeticException ex) {
                throw new BusinessException(
                        "FILTER_FAILURE", "price/qty scale incompatible with symbol rules", HttpStatus.BAD_REQUEST);
            }
            if (stopLimit) {
                boolean hasStop = cmd.stopPrice() != null && cmd.stopPrice().signum() > 0;
                if (!hasStop && trailingDelta == null) {
                    throw new BusinessException(
                            "STOP_PRICE_REQUIRED",
                            "stopPrice or trailingDelta required",
                            HttpStatus.BAD_REQUEST);
                }
                if (hasStop) {
                    try {
                        stopPrice = PreTradeFilters.canonicalPrice(rules, cmd.stopPrice());
                    } catch (ArithmeticException ex) {
                        throw new BusinessException(
                                "FILTER_FAILURE",
                                "stopPrice scale incompatible with symbol rules",
                                HttpStatus.BAD_REQUEST);
                    }
                }
            }
            BigDecimal notional = price.multiply(qty).setScale(priceScale, RoundingMode.HALF_UP);
            if ("BUY".equals(side)) {
                BigDecimal feeBuffer = notional
                        .multiply(BigDecimal.valueOf(rules.takerFeeBps()))
                        .divide(BigDecimal.valueOf(10000), priceScale, RoundingMode.HALF_UP);
                reserveAmount = notional.add(feeBuffer);
            } else {
                reserveAmount = qty;
            }
        }
        BigDecimal icebergQty = IcebergRules.validateAndCanonical(rules, type, tif, qty, cmd.icebergQty());
        if (icebergQty != null) {
            assertIcebergOpenOrderLimit(cmd.accountId(), cmd.symbol().toUpperCase(), 1);
        }
        Long goodTillDate = GtdRules.validateAndCanonical(type, tif, cmd.goodTillDate());

        BigDecimal maxAssetPrice = price;
        if (maxAssetPrice == null) {
            maxAssetPrice = referencePrice(cmd.symbol().toUpperCase(), side);
        }
        Map<String, BigDecimal> maxAssetLimits =
                myFiltersService == null
                        ? Map.of()
                        : myFiltersService.loadMaxAssetLimits(cmd.accountId());
        MaxAssetRules.validate(rules, side, maxAssetPrice, qty, quoteOrderQty, maxAssetLimits);

        return new PreparedPlace(
                side,
                type,
                tif,
                stpMode,
                market,
                stopOrder,
                price,
                stopPrice,
                trailingDelta,
                icebergQty,
                goodTillDate,
                qty,
                quoteOrderQty,
                reserveAsset,
                reserveAmount);
    }

    /**
     * Binance Spot {@code POST /api/v3/order/test}: run the same pre-trade validation as place,
     * without ledger reserve, persistence, or matching.
     *
     * @return empty object on success (Binance-compatible)
     */
    public Map<String, Object> testPlace(PlaceOrderCommand cmd) {
        prepareValidatedOrder(cmd);
        return Map.of();
    }

    /**
     * Binance Spot {@code POST /api/v3/sor/order}: LIMIT/MARKET only; LOCAL single-book sets
     * {@code usedSor=true}, {@code workingFloor=EXCHANGE}.
     */
    @Transactional
    public OrderView placeSor(PlaceOrderCommand cmd) {
        String type = cmd.type() == null ? "" : cmd.type().trim().toUpperCase();
        if (!"LIMIT".equals(type) && !"MARKET".equals(type)) {
            throw new BusinessException(
                    "UNSUPPORTED_TYPE",
                    "SOR only supports LIMIT and MARKET",
                    HttpStatus.BAD_REQUEST);
        }
        if (cmd.quoteOrderQty() != null) {
            throw new BusinessException(
                    "UNSUPPORTED_QUOTE_ORDER",
                    "SOR does not support quoteOrderQty",
                    HttpStatus.BAD_REQUEST);
        }
        if (cmd.stopPrice() != null
                || cmd.trailingDelta() != null
                || cmd.goodTillDate() != null
                || cmd.deferredPlacement()) {
            throw new BusinessException(
                    "UNSUPPORTED_SOR_PARAMS",
                    "SOR does not support stop/trailing/GTD/deferred placement",
                    HttpStatus.BAD_REQUEST);
        }
        symbolCatalog.requireSorEligible(cmd.symbol());
        return place(cmd, true);
    }

    @Transactional
    public OrderView place(PlaceOrderCommand cmd) {
        return place(cmd, false);
    }

    @Transactional
    OrderView place(PlaceOrderCommand cmd, boolean usedSor) {
        String clientOrderId = cmd.clientOrderId().trim();
        OrderView existing = findByClientOrderId(cmd.accountId(), clientOrderId);
        if (existing != null) {
            return existing;
        }

        orderCountLimitService.assertCanPlace(cmd.accountId());

        PreparedPlace prepared = prepareValidatedOrder(cmd);
        String side = prepared.side();
        String type = prepared.type();
        String tif = prepared.tif();
        String stpMode = prepared.stpMode();
        boolean market = prepared.market();
        boolean stopOrder = prepared.stopOrder();
        BigDecimal price = prepared.price();
        BigDecimal stopPrice = prepared.stopPrice();
        Long trailingDelta = prepared.trailingDelta();
        BigDecimal icebergQty = prepared.icebergQty();
        Long goodTillDate = prepared.goodTillDate();
        BigDecimal qty = prepared.qty();
        BigDecimal quoteOrderQty = prepared.quoteOrderQty();
        String reserveAsset = prepared.reserveAsset();
        BigDecimal reserveAmount = prepared.reserveAmount();

        String reserveKey = "order-reserve:" + cmd.accountId() + ":" + clientOrderId;
        ReservationResult reservation = ledgerService.reserve(
                cmd.accountId(),
                reserveAsset,
                reserveAmount,
                "ORDER",
                clientOrderId,
                reserveKey);

        boolean deferred = cmd.deferredPlacement();
        OrderStatus initialStatus = deferred
                ? OrderStatus.PENDING_NEW
                : (stopOrder ? OrderStatus.PENDING_TRIGGER : OrderStatus.NEW);
        BigDecimal persistPrice = price;
        BigDecimal persistStop = stopPrice;
        Long orderListId = cmd.orderListId();
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var ps = connection.prepareStatement(
                    """
                    INSERT INTO orders (
                      client_order_id, user_id, account_id, symbol, side, ord_type, tif,
                      price, stop_price, orig_qty, executed_qty, cum_quote, status, reservation_id, mode, triggered,
                      order_list_id, self_trade_prevention_mode, trailing_delta, iceberg_qty, good_till_date,
                      used_sor, working_floor
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, ?, ?, 'LOCAL', FALSE, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    new String[] {"id"});
            ps.setString(1, clientOrderId);
            ps.setObject(2, cmd.userId());
            ps.setObject(3, cmd.accountId());
            ps.setString(4, cmd.symbol().toUpperCase());
            ps.setString(5, side);
            ps.setString(6, type);
            ps.setString(7, tif);
            ps.setBigDecimal(8, persistPrice);
            ps.setBigDecimal(9, persistStop);
            ps.setBigDecimal(10, qty);
            ps.setString(11, initialStatus.name());
            ps.setObject(12, reservation.reservationId());
            if (orderListId == null) {
                ps.setObject(13, null);
            } else {
                ps.setLong(13, orderListId);
            }
            ps.setString(14, stpMode);
            if (trailingDelta == null) {
                ps.setObject(15, null);
            } else {
                ps.setLong(15, trailingDelta);
            }
            ps.setBigDecimal(16, icebergQty);
            if (goodTillDate == null) {
                ps.setObject(17, null);
            } else {
                ps.setObject(17, java.time.OffsetDateTime.ofInstant(
                        java.time.Instant.ofEpochMilli(goodTillDate), java.time.ZoneOffset.UTC));
            }
            ps.setBoolean(18, usedSor);
            ps.setString(19, usedSor ? "EXCHANGE" : null);
            return ps;
        }, keyHolder);

        long orderId = keyHolder.getKey().longValue();
        appendEvent(orderId, "CREATED", null, initialStatus, "reservation=" + reservation.reservationId());
        // Binance unfilled order count: place increments; first fill decrements; cancel does not.
        orderCountLimitService.onOrderPlaced(cmd.accountId(), orderId);

        if (deferred) {
            OrderView view = requireOrder(orderId);
            userDataPublisher.publishExecutionReport(view, "NEW", null, null);
            userDataPublisher.publishAccountPosition(cmd.accountId());
            return view;
        }

        if (stopOrder) {
            OrderView view = requireOrder(orderId);
            userDataPublisher.publishExecutionReport(view, "NEW", null, null);
            userDataPublisher.publishAccountPosition(cmd.accountId());
            // Binance Spot LAST_PRICE: use last trade, not best bid/ask (book can sit far from last).
            // Trailing without stopPrice arms on the *next* tick after place (not current last).
            BigDecimal last = lastTradePrice(cmd.symbol().toUpperCase());
            if (last != null) {
                if (trailingDelta != null) {
                    if (stopPrice != null && StopTriggerRules.shouldTrigger(type, side, stopPrice, last)) {
                        activateOne(orderId, last);
                        view = requireOrder(orderId);
                    }
                } else if (StopTriggerRules.shouldTrigger(type, side, stopPrice, last)) {
                    activateOne(orderId, last);
                    view = requireOrder(orderId);
                }
            }
            return view;
        }

        String matchType = market ? "MARKET" : "LIMIT";
        MatchResultDto match = matchingClient.place(new MatchingClient.PlaceRequest(
                cmd.symbol().toUpperCase(),
                orderId,
                cmd.accountId(),
                side,
                price,
                qty,
                tif,
                matchType,
                quoteOrderQty,
                stpMode,
                icebergQty));
        persistPreventedMatches(cmd.symbol().toUpperCase(), match);
        applyExpiredMakersFromStp(match);
        applyStpDecrementsToOpenMakers(match);
        if (match.trades() != null) {
            for (TradeDto trade : match.trades()) {
                clearingService.applyTrade(trade);
            }
        }
        if (Boolean.TRUE.equals(match.expired())) {
            expireRemaining(orderId, reservation.reservationId(), market ? "MARKET" : expireReasonForMatch(match, tif));
        } else if (market) {
            // Release unused quote reservation remainder after market fill.
            ledgerService.release(reservation.reservationId(), "order-market-release:" + orderId);
        }
        OrderView view = requireOrder(orderId);
        boolean hadTrades = match.trades() != null && !match.trades().isEmpty();
        // Fills already emitted from ClearingService; publish NEW for resting / no-fill accepts.
        if (!hadTrades && !"EXPIRED".equals(view.status()) && !"EXPIRED_IN_MATCH".equals(view.status()) && !"CANCELED".equals(view.status())) {
            userDataPublisher.publishExecutionReport(view, "NEW", null, null);
            userDataPublisher.publishAccountPosition(cmd.accountId());
            // Resting accept changes the book; trades already emit depth via market outbox.
            events.publishEvent(new BookChangedEvent(cmd.symbol().toUpperCase()));
        } else if (!hadTrades) {
            // EXPIRED/CANCELED paths publish inside expireRemaining/cancel.
            userDataPublisher.publishAccountPosition(cmd.accountId());
        }
        return view;
    }

    /**
     * Activate PENDING_TRIGGER stop-limits whose stopPrice is hit by {@code lastPrice}.
     * Called after trade settlement / ticker updates (AFTER_COMMIT listener).
     */
    @Transactional
    public int activateStops(String symbol, BigDecimal lastPrice) {
        if (symbol == null || lastPrice == null || lastPrice.signum() <= 0) {
            return 0;
        }
        String sym = symbol.toUpperCase();
        List<Long> candidates = jdbc.query(
                """
                SELECT id FROM orders
                WHERE symbol = ? AND status = 'PENDING_TRIGGER' AND triggered = FALSE
                ORDER BY id
                FOR UPDATE
                """,
                (rs, i) -> rs.getLong(1),
                sym);
        int activated = 0;
        for (Long orderId : candidates) {
            if (activateOne(orderId, lastPrice)) {
                activated++;
            }
        }
        return activated;
    }

    private boolean activateOne(long orderId, BigDecimal lastPrice) {
        Map<String, Object> row = jdbc.query(
                """
                SELECT id, account_id, symbol, side, ord_type, tif, price, stop_price, orig_qty,
                       status, reservation_id, triggered, self_trade_prevention_mode,
                       trailing_delta, trail_extreme, trailing_armed, iceberg_qty
                FROM orders WHERE id = ? FOR UPDATE
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    Map<String, Object> m = new java.util.HashMap<>();
                    m.put("id", rs.getLong("id"));
                    m.put("account_id", rs.getObject("account_id"));
                    m.put("symbol", rs.getString("symbol"));
                    m.put("side", rs.getString("side"));
                    m.put("ord_type", rs.getString("ord_type"));
                    m.put("tif", rs.getString("tif"));
                    m.put("price", rs.getBigDecimal("price"));
                    m.put("stop_price", rs.getBigDecimal("stop_price"));
                    m.put("orig_qty", rs.getBigDecimal("orig_qty"));
                    m.put("status", rs.getString("status"));
                    m.put("reservation_id", rs.getObject("reservation_id"));
                    m.put("triggered", rs.getBoolean("triggered"));
                    m.put("self_trade_prevention_mode", rs.getString("self_trade_prevention_mode"));
                    Object td = rs.getObject("trailing_delta");
                    m.put("trailing_delta", td instanceof Number n ? n.longValue() : null);
                    m.put("trail_extreme", rs.getBigDecimal("trail_extreme"));
                    m.put("trailing_armed", rs.getBoolean("trailing_armed"));
                    m.put("iceberg_qty", rs.getBigDecimal("iceberg_qty"));
                    return m;
                },
                orderId);
        if (row == null) {
            return false;
        }
        if (!OrderStatus.PENDING_TRIGGER.name().equals(row.get("status")) || Boolean.TRUE.equals(row.get("triggered"))) {
            return false;
        }
        String type = (String) row.get("ord_type");
        String side = (String) row.get("side");
        BigDecimal stop = (BigDecimal) row.get("stop_price");
        Long trailingDelta = (Long) row.get("trailing_delta");

        if (trailingDelta != null) {
            boolean armed = Boolean.TRUE.equals(row.get("trailing_armed"));
            BigDecimal extreme = (BigDecimal) row.get("trail_extreme");
            if (!armed) {
                if (stop != null) {
                    if (!StopTriggerRules.shouldTrigger(type, side, stop, lastPrice)) {
                        return false;
                    }
                }
                // Arm on this tick; do not fire the callback on the same price print.
                jdbc.update(
                        """
                        UPDATE orders
                        SET trailing_armed = TRUE, trail_extreme = ?, updated_at = NOW()
                        WHERE id = ?
                        """,
                        lastPrice,
                        orderId);
                return false;
            }
            extreme = TrailingStopRules.updateExtreme(side, extreme, lastPrice);
            if (!TrailingStopRules.shouldTrailTrigger(side, extreme, lastPrice, trailingDelta)) {
                jdbc.update(
                        "UPDATE orders SET trail_extreme = ?, updated_at = NOW() WHERE id = ?",
                        extreme,
                        orderId);
                return false;
            }
            jdbc.update(
                    "UPDATE orders SET trail_extreme = ?, updated_at = NOW() WHERE id = ?",
                    extreme,
                    orderId);
        } else if (!StopTriggerRules.shouldTrigger(type, side, stop, lastPrice)) {
            return false;
        }

        transition(orderId, OrderStatus.PENDING_TRIGGER, OrderStatus.NEW, "stop triggered last=" + lastPrice);
        jdbc.update("UPDATE orders SET triggered = TRUE, updated_at = NOW() WHERE id = ?", orderId);

        boolean asMarket = StopTriggerRules.isStopMarketType(type);
        MatchResultDto match = matchingClient.place(new MatchingClient.PlaceRequest(
                (String) row.get("symbol"),
                orderId,
                (UUID) row.get("account_id"),
                side,
                asMarket ? null : (BigDecimal) row.get("price"),
                (BigDecimal) row.get("orig_qty"),
                asMarket ? "IOC" : (String) row.get("tif"),
                asMarket ? "MARKET" : "LIMIT",
                null,
                (String) row.get("self_trade_prevention_mode"),
                asMarket ? null : (BigDecimal) row.get("iceberg_qty")));
        persistPreventedMatches((String) row.get("symbol"), match);
        applyExpiredMakersFromStp(match);
        applyStpDecrementsToOpenMakers(match);
        if (match.trades() != null) {
            for (TradeDto trade : match.trades()) {
                clearingService.applyTrade(trade);
            }
        }
        if (Boolean.TRUE.equals(match.expired())) {
            expireRemaining(
                    orderId,
                    (UUID) row.get("reservation_id"),
                    asMarket ? "MARKET" : (String) row.get("tif"));
        } else if (asMarket) {
            ledgerService.release((UUID) row.get("reservation_id"), "order-market-release:" + orderId);
        }
        OrderView view = requireOrder(orderId);
        boolean hadTrades = match.trades() != null && !match.trades().isEmpty();
        if (!hadTrades && !"EXPIRED".equals(view.status()) && !"EXPIRED_IN_MATCH".equals(view.status()) && !"CANCELED".equals(view.status())) {
            userDataPublisher.publishExecutionReport(view, "NEW", null, lastPrice);
            events.publishEvent(new BookChangedEvent((String) row.get("symbol")));
        }
        userDataPublisher.publishAccountPosition((UUID) row.get("account_id"));
        return true;
    }

    @SuppressWarnings("unchecked")
    private BigDecimal estimateBaseFromQuote(
            String symbol, BigDecimal quoteBudget, SymbolRules rules, String side) {
        Map<String, Object> book = matchingClient.book(symbol, 200);
        // BUY spends quote on asks; SELL receives quote from bids.
        Object levelsObj = "BUY".equals(side) ? book.get("asks") : book.get("bids");
        BigDecimal quoteLeft = quoteBudget;
        BigDecimal base = BigDecimal.ZERO;
        if (levelsObj instanceof List<?> levels) {
            for (Object row : levels) {
                if (quoteLeft.signum() <= 0) {
                    break;
                }
                if (!(row instanceof List<?> lvl) || lvl.size() < 2) {
                    continue;
                }
                BigDecimal px = new BigDecimal(String.valueOf(lvl.get(0)));
                BigDecimal avail = new BigDecimal(String.valueOf(lvl.get(1)));
                if (px.signum() <= 0) {
                    continue;
                }
                BigDecimal maxByQuote = quoteLeft.divide(px, rules.qtyScale(), RoundingMode.DOWN);
                BigDecimal take = maxByQuote.min(avail);
                if (take.signum() <= 0) {
                    break;
                }
                base = base.add(take);
                quoteLeft = quoteLeft.subtract(px.multiply(take));
            }
        }
        if (base.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        // DOWN so matching (also DOWN) never fills above OMS origQty when capped.
        return base.setScale(rules.qtyScale(), RoundingMode.DOWN);
    }

    @SuppressWarnings("unchecked")
    private void assertOpenOrderLimits(
            UUID accountId, String symbol, SymbolRules rules, int additionalOpen, int additionalAlgo) {
        int open = countOpenOrders(accountId, symbol);
        int algo = countOpenAlgoOrders(accountId, symbol);
        OpenOrderLimits.assertWithinLimits(rules, open, algo, additionalOpen, additionalAlgo);
    }

    private void assertIcebergOpenOrderLimit(UUID accountId, String symbol, int additionalIceberg) {
        int openIceberg = countOpenIcebergOrders(accountId, symbol);
        OpenOrderLimits.assertIcebergWithinLimit(
                openIceberg, additionalIceberg, IcebergRules.DEFAULT_MAX_NUM_ICEBERG_ORDERS);
    }

    private int countOpenOrders(UUID accountId, String symbol) {
        Integer n = jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM orders
                WHERE account_id = ? AND symbol = ?
                  AND status IN ('PENDING_NEW', 'PENDING_TRIGGER', 'NEW', 'PARTIALLY_FILLED')
                """,
                Integer.class,
                accountId,
                symbol);
        return n == null ? 0 : n;
    }

    private int countOpenAlgoOrders(UUID accountId, String symbol) {
        Integer n = jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM orders
                WHERE account_id = ? AND symbol = ?
                  AND status IN ('PENDING_NEW', 'PENDING_TRIGGER', 'NEW', 'PARTIALLY_FILLED')
                  AND ord_type IN ('STOP_LOSS', 'TAKE_PROFIT', 'STOP_LOSS_LIMIT', 'TAKE_PROFIT_LIMIT')
                """,
                Integer.class,
                accountId,
                symbol);
        return n == null ? 0 : n;
    }

    private int countOpenIcebergOrders(UUID accountId, String symbol) {
        Integer n = jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM orders
                WHERE account_id = ? AND symbol = ?
                  AND status IN ('PENDING_NEW', 'PENDING_TRIGGER', 'NEW', 'PARTIALLY_FILLED')
                  AND iceberg_qty IS NOT NULL
                """,
                Integer.class,
                accountId,
                symbol);
        return n == null ? 0 : n;
    }

    private BigDecimal referencePrice(String symbol, String side) {
        BigDecimal ref = optionalReferencePrice(symbol, side);
        if (ref != null) {
            return ref;
        }
        throw new BusinessException("NO_LIQUIDITY", "No book or ticker for MARKET", HttpStatus.BAD_REQUEST);
    }

    /**
     * Last traded price for stop LAST_PRICE triggers.
     * Prefer {@code trades} (settled in OMS TX) over {@code market_ticker} (async outbox).
     */
    private BigDecimal lastTradePrice(String symbol) {
        BigDecimal fromTrades = jdbc.query(
                """
                SELECT price FROM trades WHERE symbol = ? ORDER BY created_at DESC, id DESC LIMIT 1
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    BigDecimal px = rs.getBigDecimal(1);
                    return px != null && px.signum() > 0 ? px : null;
                },
                symbol);
        if (fromTrades != null) {
            return fromTrades;
        }
        return jdbc.query(
                "SELECT last_price FROM market_ticker WHERE symbol = ?",
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    BigDecimal last = rs.getBigDecimal(1);
                    return last != null && last.signum() > 0 ? last : null;
                },
                symbol);
    }

    /**
     * PERCENT_PRICE reference: when {@code avgPriceMins > 0}, prefer tape VWAP over book/last
     * (Binance Spot {@code avgPriceMins} semantics).
     */
    private BigDecimal percentPriceReference(String symbol, String side, SymbolRules rules) {
        BigDecimal vwap = null;
        if (rules.avgPriceMins() > 0) {
            vwap = volumeWeightedAvg(symbol, rules.avgPriceMins());
        }
        return PercentPriceReference.resolve(rules, vwap, optionalReferencePrice(symbol, side));
    }

    /** LOCAL tape VWAP over the last {@code mins} minutes; null when no prints. */
    private BigDecimal volumeWeightedAvg(String symbol, int mins) {
        int window = Math.min(Math.max(mins, 1), 60);
        java.time.Instant since = java.time.Instant.now().minus(window, java.time.temporal.ChronoUnit.MINUTES);
        List<AvgPrice.TradePrint> prints = jdbc.query(
                """
                SELECT price, qty, traded_at
                FROM market_trade_tape
                WHERE symbol = ? AND traded_at >= ?
                ORDER BY traded_at ASC, id ASC
                """,
                (rs, i) -> new AvgPrice.TradePrint(
                        rs.getBigDecimal("price"),
                        rs.getBigDecimal("qty"),
                        rs.getTimestamp("traded_at").toInstant().toEpochMilli()),
                symbol,
                java.sql.Timestamp.from(since));
        Object price = AvgPrice.fromTrades(window, prints, java.time.Instant.now().toEpochMilli()).get("price");
        if (price == null) {
            return null;
        }
        return new BigDecimal(String.valueOf(price));
    }

    /** Best opposite / last / mid for PERCENT_PRICE; null when book+ticker empty (bootstrap). */
    @SuppressWarnings("unchecked")
    private BigDecimal optionalReferencePrice(String symbol, String side) {
        try {
            Map<String, Object> book = matchingClient.book(symbol, 50);
            Object levelsObj = "BUY".equals(side) ? book.get("asks") : book.get("bids");
            if (levelsObj instanceof List<?> levels && !levels.isEmpty()) {
                Object first = levels.getFirst();
                if (first instanceof List<?> lvl && !lvl.isEmpty()) {
                    return new BigDecimal(String.valueOf(lvl.getFirst()));
                }
            }
            // Mid from both sides when side-specific book empty.
            Object bidsObj = book.get("bids");
            Object asksObj = book.get("asks");
            BigDecimal bid = null;
            BigDecimal ask = null;
            if (bidsObj instanceof List<?> bids && !bids.isEmpty() && bids.getFirst() instanceof List<?> bl && !bl.isEmpty()) {
                bid = new BigDecimal(String.valueOf(bl.getFirst()));
            }
            if (asksObj instanceof List<?> asks && !asks.isEmpty() && asks.getFirst() instanceof List<?> al && !al.isEmpty()) {
                ask = new BigDecimal(String.valueOf(al.getFirst()));
            }
            if (bid != null && ask != null) {
                return bid.add(ask).divide(new BigDecimal("2"), 8, RoundingMode.HALF_UP);
            }
            if (bid != null) {
                return bid;
            }
            if (ask != null) {
                return ask;
            }
        } catch (Exception ignored) {
            // matching down / unreachable: fall through to ticker
        }
        return jdbc.query(
                "SELECT last_price FROM market_ticker WHERE symbol = ?",
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    BigDecimal last = rs.getBigDecimal(1);
                    return last != null && last.signum() > 0 ? last : null;
                },
                symbol);
    }

    @SuppressWarnings("unchecked")
    private BigDecimal estimateBuyQuote(String symbol, BigDecimal qty, int priceScale) {
        Map<String, Object> book = matchingClient.book(symbol, 200);
        Object asksObj = book.get("asks");
        BigDecimal need = qty;
        BigDecimal quote = BigDecimal.ZERO;
        if (asksObj instanceof List<?> asks) {
            for (Object row : asks) {
                if (need.signum() <= 0) {
                    break;
                }
                if (!(row instanceof List<?> lvl) || lvl.size() < 2) {
                    continue;
                }
                BigDecimal px = new BigDecimal(String.valueOf(lvl.get(0)));
                BigDecimal avail = new BigDecimal(String.valueOf(lvl.get(1)));
                BigDecimal take = need.min(avail);
                quote = quote.add(px.multiply(take));
                need = need.subtract(take);
            }
        }
        if (need.signum() > 0) {
            BigDecimal ref = referencePrice(symbol, "BUY");
            quote = quote.add(ref.multiply(need));
        }
        if (quote.signum() <= 0) {
            throw new BusinessException("NO_LIQUIDITY", "Cannot estimate MARKET buy notional", HttpStatus.BAD_REQUEST);
        }
        return quote.setScale(priceScale, RoundingMode.HALF_UP);
    }


    /**
     * STP DECREMENT may leave the maker resting with reduced available qty. Sync OMS
     * {@code prevented_qty} + reservation without canceling the order.
     */
    private void applyStpDecrementsToOpenMakers(MatchResultDto match) {
        if (match == null || match.preventedMatches() == null || match.preventedMatches().isEmpty()) {
            return;
        }
        java.util.HashSet<Long> fullyExpired = new java.util.HashSet<>();
        if (match.expiredMakerOrderIds() != null) {
            fullyExpired.addAll(match.expiredMakerOrderIds());
        }
        for (MatchingClient.PreventedMatchDto p : match.preventedMatches()) {
            if (p == null || p.selfTradePreventionMode() == null) {
                continue;
            }
            if (!"DECREMENT".equalsIgnoreCase(p.selfTradePreventionMode())) {
                continue;
            }
            long makerId = p.makerOrderId();
            if (fullyExpired.contains(makerId)) {
                continue;
            }
            BigDecimal delta = p.makerPreventedQuantity();
            if (delta == null || delta.signum() <= 0) {
                continue;
            }
            reduceOpenMakerForStpDecrement(makerId, delta);
        }
    }

    private void reduceOpenMakerForStpDecrement(long orderId, BigDecimal preventedDelta) {
        Map<String, Object> row = loadOrderForUpdate(orderId);
        if (row == null) {
            return;
        }
        OrderStatus current = OrderStatus.valueOf((String) row.get("status"));
        if (!current.isOpen()) {
            return;
        }
        BigDecimal orig = (BigDecimal) row.get("orig_qty");
        BigDecimal executed = (BigDecimal) row.get("executed_qty");
        BigDecimal prevPrevented = row.get("prevented_qty") instanceof BigDecimal pq ? pq : BigDecimal.ZERO;
        BigDecimal newPrevented = prevPrevented.add(preventedDelta);
        BigDecimal remaining = orig.subtract(executed == null ? BigDecimal.ZERO : executed).subtract(newPrevented);
        if (remaining.signum() < 0) {
            throw new BusinessException(
                    "STP_DECREMENT_OVERFLOW",
                    "prevented qty exceeds remaining for order " + orderId,
                    HttpStatus.CONFLICT);
        }
        UUID oldReservation = (UUID) row.get("reservation_id");
        if (oldReservation != null) {
            ledgerService.release(oldReservation, "order-stp-decrement-release:" + orderId + ":" + oldReservation);
        }
        if (remaining.signum() == 0) {
            jdbc.update(
                    """
                    UPDATE orders
                    SET prevented_qty = ?, reservation_id = NULL, updated_at = NOW()
                    WHERE id = ?
                    """,
                    newPrevented,
                    orderId);
            expireRemaining(orderId, null, "STP");
            return;
        }

        String symbol = ((String) row.get("symbol")).toUpperCase();
        String side = (String) row.get("side");
        BigDecimal price = (BigDecimal) row.get("price");
        SymbolRules rules = symbolCatalog.requireTrading(symbol);
        int priceScale = rules.priceScale();
        BigDecimal reserveAmount;
        String reserveAsset = "BUY".equals(side) ? rules.quoteAsset() : rules.baseAsset();
        if ("BUY".equals(side)) {
            BigDecimal notional = price.multiply(remaining).setScale(priceScale, RoundingMode.HALF_UP);
            BigDecimal feeBuffer = notional
                    .multiply(BigDecimal.valueOf(rules.takerFeeBps()))
                    .divide(BigDecimal.valueOf(10000), priceScale, RoundingMode.HALF_UP);
            reserveAmount = notional.add(feeBuffer);
        } else {
            reserveAmount = remaining;
        }
        ReservationResult reservation = ledgerService.reserve(
                (UUID) row.get("account_id"),
                reserveAsset,
                reserveAmount,
                "ORDER",
                String.valueOf(orderId),
                "order-stp-decrement-reserve:" + orderId + ":" + UUID.randomUUID());
        jdbc.update(
                """
                UPDATE orders
                SET prevented_qty = ?, reservation_id = ?, updated_at = NOW()
                WHERE id = ?
                """,
                newPrevented,
                reservation.reservationId(),
                orderId);
        appendEvent(
                orderId,
                "STP_DECREMENT",
                current,
                current,
                "preventedDelta=" + preventedDelta.toPlainString() + ",preventedQty=" + newPrevented.toPlainString());
        userDataPublisher.publishExecutionReport(requireOrder(orderId), "TRADE_PREVENTION", null, null);
        userDataPublisher.publishAccountPosition((UUID) row.get("account_id"));
    }


    /** Cancel resting makers removed by STP EXPIRE_MAKER / EXPIRE_BOTH. */
    private void applyExpiredMakersFromStp(MatchResultDto match) {
        if (match == null || match.expiredMakerOrderIds() == null || match.expiredMakerOrderIds().isEmpty()) {
            return;
        }
        for (Long makerId : match.expiredMakerOrderIds()) {
            if (makerId == null) {
                continue;
            }
            Map<String, Object> row = loadOrderForUpdate(makerId);
            if (row == null) {
                continue;
            }
            OrderStatus current = OrderStatus.valueOf((String) row.get("status"));
            if (!current.isOpen()) {
                continue;
            }
            expireOneDueToStp(makerId, row);
        }
    }

    /** Persist STP prevented-match audit rows (Binance myPreventedMatches). */
    private void persistPreventedMatches(String symbol, MatchResultDto match) {
        if (match == null || match.preventedMatches() == null || match.preventedMatches().isEmpty()) {
            return;
        }
        String sym = symbol == null ? null : symbol.toUpperCase();
        for (MatchingClient.PreventedMatchDto p : match.preventedMatches()) {
            if (p == null) {
                continue;
            }
            UUID accountId = p.takerAccountId() != null ? p.takerAccountId() : p.makerAccountId();
            if (accountId == null) {
                continue;
            }
            jdbc.update(
                    """
                    INSERT INTO prevented_matches (
                      symbol, account_id, taker_order_id, maker_order_id, price,
                      taker_prevented_qty, maker_prevented_qty, self_trade_prevention_mode
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    sym,
                    accountId,
                    p.takerOrderId(),
                    p.makerOrderId(),
                    p.price() == null ? BigDecimal.ZERO : p.price(),
                    p.takerPreventedQuantity() == null ? BigDecimal.ZERO : p.takerPreventedQuantity(),
                    p.makerPreventedQuantity() == null ? BigDecimal.ZERO : p.makerPreventedQuantity(),
                    p.selfTradePreventionMode() == null ? "NONE" : p.selfTradePreventionMode());
        }
    }

    private static String expireReasonForMatch(MatchResultDto match, String tif) {
        if (match != null
                && match.preventedMatches() != null
                && !match.preventedMatches().isEmpty()) {
            return "STP";
        }
        return tif;
    }

    /** STP removed maker from book; mark EXPIRED_IN_MATCH and release reservation. */
    private void expireOneDueToStp(long orderId, Map<String, Object> row) {
        OrderStatus current = OrderStatus.valueOf((String) row.get("status"));
        if (!current.isOpen()) {
            return;
        }
        if (!current.canTransitionTo(OrderStatus.EXPIRED_IN_MATCH)) {
            return;
        }
        UUID reservationId = (UUID) row.get("reservation_id");
        if (reservationId != null) {
            jdbc.update(
                    """
                    UPDATE orders SET reservation_id = NULL, updated_at = NOW()
                    WHERE reservation_id = ? AND id <> ? AND status IN ('PENDING_NEW','PENDING_TRIGGER','NEW','PARTIALLY_FILLED')
                    """,
                    reservationId,
                    orderId);
            ledgerService.release(reservationId, "order-stp-expire:" + orderId);
        }
        BigDecimal orig = row.get("orig_qty") instanceof BigDecimal o ? o : null;
        BigDecimal executed = row.get("executed_qty") instanceof BigDecimal e ? e : BigDecimal.ZERO;
        BigDecimal prev = row.get("prevented_qty") instanceof BigDecimal pq ? pq : BigDecimal.ZERO;
        if (orig != null) {
            BigDecimal remaining = orig.subtract(executed == null ? BigDecimal.ZERO : executed).subtract(prev);
            if (remaining.signum() > 0) {
                jdbc.update(
                        """
                        UPDATE orders SET prevented_qty = ?, updated_at = NOW() WHERE id = ?
                        """,
                        prev.add(remaining),
                        orderId);
            }
        }
        transition(orderId, current, OrderStatus.EXPIRED_IN_MATCH, "STP expired maker");
        OrderView view = requireOrder(orderId);
        userDataPublisher.publishExecutionReport(view, "EXPIRED_IN_MATCH", null, null);
        userDataPublisher.publishAccountPosition(view.accountId());
        publishTerminalIfListed(view, OrderStatus.EXPIRED_IN_MATCH.name());
        events.publishEvent(new BookChangedEvent(view.symbol()));
    }


    private void expireRemaining(long orderId, UUID reservationId, String tif) {
        Map<String, Object> row = jdbc.query(
                "SELECT status FROM orders WHERE id = ? FOR UPDATE",
                rs -> rs.next() ? Map.<String, Object>of("status", rs.getString("status")) : null,
                orderId);
        if (row == null) {
            return;
        }
        OrderStatus current = OrderStatus.valueOf((String) row.get("status"));
        if (current.isTerminal()) {
            return;
        }
        if (reservationId != null) {
            ledgerService.release(reservationId, "order-expire:" + orderId);
        }
        boolean stp = "STP".equals(tif);
        String reason = switch (tif) {
            case "IOC" -> "IOC unfilled remainder expired";
            case "FOK" -> "FOK could not fully fill";
            case "GTX" -> "GTX post-only would take liquidity";
            case "GTD" -> "GTD goodTillDate reached";
            case "MARKET" -> "MARKET unfilled remainder expired";
            case "STP" -> "STP prevented match exhausted remaining qty";
            default -> "order expired";
        };
        OrderStatus terminal = stp ? OrderStatus.EXPIRED_IN_MATCH : OrderStatus.EXPIRED;
        if (stp) {
            jdbc.update(
                    """
                    UPDATE orders
                    SET prevented_qty = GREATEST(prevented_qty, orig_qty - executed_qty),
                        updated_at = NOW()
                    WHERE id = ?
                    """,
                    orderId);
        }
        transition(orderId, current, terminal, reason);
        OrderView view = requireOrder(orderId);
        userDataPublisher.publishExecutionReport(view, terminal.name(), null, null);
        userDataPublisher.publishAccountPosition(view.accountId());
        publishTerminalIfListed(view, terminal.name());
    }

    /**
     * Expire open GTD orders whose {@code good_till_date} has passed.
     *
     * @return number of orders expired in this sweep
     */
    @Transactional
    public int expireDueGtdOrders() {
        List<Long> due = jdbc.query(
                """
                SELECT id FROM orders
                WHERE tif = 'GTD'
                  AND good_till_date IS NOT NULL
                  AND good_till_date <= NOW()
                  AND status IN ('NEW', 'PARTIALLY_FILLED')
                ORDER BY id
                FOR UPDATE SKIP LOCKED
                """,
                (rs, i) -> rs.getLong(1));
        int n = 0;
        for (Long orderId : due) {
            Map<String, Object> row = loadOrderForUpdate(orderId);
            if (row == null) {
                continue;
            }
            OrderStatus current = OrderStatus.valueOf((String) row.get("status"));
            if (!current.isOpen()) {
                continue;
            }
            expireGtdOne(orderId, row);
            n++;
        }
        return n;
    }

    private void expireGtdOne(long orderId, Map<String, Object> row) {
        OrderStatus current = OrderStatus.valueOf((String) row.get("status"));
        if (current.isTerminal()) {
            return;
        }
        boolean wasOnBook =
                current != OrderStatus.PENDING_TRIGGER && current != OrderStatus.PENDING_NEW;
        if (wasOnBook) {
            matchingClient.cancel(new MatchingClient.CancelRequest((String) row.get("symbol"), orderId));
        }
        UUID reservationId = (UUID) row.get("reservation_id");
        if (reservationId != null) {
            jdbc.update(
                    """
                    UPDATE orders SET reservation_id = NULL, updated_at = NOW()
                    WHERE reservation_id = ? AND id <> ? AND status IN ('PENDING_NEW','PENDING_TRIGGER','NEW','PARTIALLY_FILLED')
                    """,
                    reservationId,
                    orderId);
            ledgerService.release(reservationId, "order-expire:" + orderId);
        }
        transition(orderId, current, OrderStatus.EXPIRED, "GTD goodTillDate reached");
        OrderView view = requireOrder(orderId);
        userDataPublisher.publishExecutionReport(view, "EXPIRED", null, null);
        userDataPublisher.publishAccountPosition(view.accountId());
        publishTerminalIfListed(view, OrderStatus.EXPIRED.name());
        if (wasOnBook) {
            events.publishEvent(new BookChangedEvent(view.symbol()));
        }
    }

    @Transactional
    public OrderView cancel(UUID userId, UUID accountId, long orderId) {
        assertAccountOwner(userId, accountId);
        Map<String, Object> row = loadOrderForUpdate(orderId);
        if (row == null) {
            throw new BusinessException("ORDER_NOT_FOUND", "Order not found", HttpStatus.NOT_FOUND);
        }
        if (!accountId.equals(row.get("account_id"))) {
            throw new BusinessException("ORDER_FORBIDDEN", "Order does not belong to account", HttpStatus.FORBIDDEN);
        }
        return cancelOneInternal(orderId, row, "canceled by user", true);
    }

    /**
     * Binance Spot {@code DELETE /api/v3/order}: resolve by {@code symbol} + {@code orderId} /
     * {@code origClientOrderId}, then cancel.
     */
    @Transactional
    public OrderView cancelByQuery(
            UUID userId, UUID accountId, String symbol, Long orderId, String origClientOrderId) {
        OrderView target = query(accountId, symbol, orderId, origClientOrderId);
        return cancel(userId, accountId, target.orderId());
    }

    /**
     * Cancel open orders with optional {@code symbol} / {@code side} / {@code type} filters.
     * {@code side}/{@code type} when set must be valid enums.
     */
    @Transactional
    public List<OrderView> cancelOpenOrders(
            UUID userId, UUID accountId, String symbol, String side, String type) {
        assertAccountOwner(userId, accountId);
        String sym = symbol == null || symbol.isBlank() ? null : symbol.trim().toUpperCase();
        String sd = OpenOrderSide.normalizeOptional(side);
        String tp = OpenOrderType.normalizeOptional(type);
        List<Long> openIds = queryOpenOrderIds(accountId, sym, sd, tp);
        List<OrderView> canceled = new java.util.ArrayList<>();
        for (Long orderId : openIds) {
            Map<String, Object> row = loadOrderForUpdate(orderId);
            if (row == null) {
                continue;
            }
            OrderStatus current = OrderStatus.valueOf((String) row.get("status"));
            if (!current.isOpen()) {
                continue;
            }
            // Skip publishTerminal per leg when bulk-canceling list mates; refresh lists at end.
            canceled.add(cancelOneInternal(orderId, row, "canceled openOrders", false));
        }
        // Close any OCO lists that no longer have open legs.
        for (OrderView v : canceled) {
            if (v.orderListIdRaw() != null) {
                refreshListStatus(v.orderListIdRaw());
            }
        }
        return canceled;
    }

    /** Backward-compatible overload (symbol / side only). */
    @Transactional
    public List<OrderView> cancelOpenOrders(UUID userId, UUID accountId, String symbol, String side) {
        return cancelOpenOrders(userId, accountId, symbol, side, null);
    }

    private List<Long> queryOpenOrderIds(UUID accountId, String symbol, String side, String type) {
        StringBuilder sql = new StringBuilder(
                """
                SELECT id FROM orders
                WHERE account_id = ?
                  AND status IN ('PENDING_NEW', 'PENDING_TRIGGER', 'NEW', 'PARTIALLY_FILLED')
                """);
        java.util.List<Object> args = new java.util.ArrayList<>();
        args.add(accountId);
        appendOpenOrderFilters(sql, args, symbol, side, type);
        sql.append(" ORDER BY id FOR UPDATE");
        return jdbc.query(sql.toString(), (rs, i) -> rs.getLong(1), args.toArray());
    }

    private static void appendOpenOrderFilters(
            StringBuilder sql, java.util.List<Object> args, String symbol, String side, String type) {
        if (symbol != null) {
            sql.append(" AND symbol = ?");
            args.add(symbol);
        }
        if (side != null) {
            sql.append(" AND side = ?");
            args.add(side);
        }
        if (type != null) {
            sql.append(" AND ord_type = ?");
            args.add(type);
        }
    }

    /**
     * After a listed order reaches FILLED/CANCELED/EXPIRED:
     * OCO: cancel sibling; OTO: activate deferred pending; OTOCO: OCO-pair or activate pendings.
     */
    @Transactional
    public void onOrderTerminal(OrderTerminalEvent event) {
        if (event == null || event.orderListId() == null) {
            return;
        }
        String st = event.status();
        if (!"FILLED".equals(st) && !"CANCELED".equals(st) && !"EXPIRED".equals(st) && !"EXPIRED_IN_MATCH".equals(st)) {
            return;
        }
        String contingency = contingencyType(event.orderListId());
        if ("OTOCO".equals(contingency) || "OPOCO".equals(contingency)) {
            handleOtocoTerminal(event.orderId(), event.orderListId(), st);
        } else if ("OTO".equals(contingency) || "OPO".equals(contingency)) {
            handleOtoTerminal(event.orderId(), event.orderListId(), st);
        } else {
            cancelOpenSiblings(event.orderId(), event.orderListId());
        }
        refreshListStatus(event.orderListId());
    }

    @Transactional
    public OcoOrderListView placeOco(PlaceOcoCommand cmd) {
        String listClientOrderId = cmd.listClientOrderId() == null ? "" : cmd.listClientOrderId().trim();
        if (listClientOrderId.isEmpty() || listClientOrderId.length() > 64) {
            throw new BusinessException(
                    "INVALID_LIST_CLIENT_ORDER_ID", "listClientOrderId required (max 64)", HttpStatus.BAD_REQUEST);
        }
        assertAccountOwner(cmd.userId(), cmd.accountId());
        OcoOrderListView existing = findListByClientOrderId(cmd.accountId(), listClientOrderId);
        if (existing != null) {
            return existing;
        }

        String side = cmd.side() == null ? "" : cmd.side().toUpperCase();
        if (!"BUY".equals(side) && !"SELL".equals(side)) {
            throw new BusinessException("INVALID_SIDE", "side must be BUY or SELL", HttpStatus.BAD_REQUEST);
        }
        if (cmd.quantity() == null || cmd.quantity().signum() <= 0) {
            throw new BusinessException("INVALID_ORDER", "quantity required", HttpStatus.BAD_REQUEST);
        }
        if (cmd.price() == null || cmd.price().signum() <= 0) {
            throw new BusinessException("INVALID_ORDER", "limit price required", HttpStatus.BAD_REQUEST);
        }
        if (cmd.stopPrice() == null || cmd.stopPrice().signum() <= 0) {
            throw new BusinessException("STOP_PRICE_REQUIRED", "stopPrice required", HttpStatus.BAD_REQUEST);
        }
        if (cmd.stopLimitPrice() == null || cmd.stopLimitPrice().signum() <= 0) {
            throw new BusinessException("INVALID_ORDER", "stopLimitPrice required", HttpStatus.BAD_REQUEST);
        }

        String aboveType = cmd.aboveType() == null || cmd.aboveType().isBlank()
                ? "LIMIT"
                : cmd.aboveType().trim().toUpperCase();
        if (!"LIMIT".equals(aboveType) && !"LIMIT_MAKER".equals(aboveType)) {
            throw new BusinessException(
                    "UNSUPPORTED_TYPE",
                    "OCO aboveType must be LIMIT or LIMIT_MAKER",
                    HttpStatus.BAD_REQUEST);
        }
        String stopType = cmd.stopLimitType() == null || cmd.stopLimitType().isBlank()
                ? "STOP_LOSS_LIMIT"
                : cmd.stopLimitType().trim().toUpperCase();
        if (!StopTriggerRules.isStopLimitType(stopType)) {
            throw new BusinessException(
                    "UNSUPPORTED_TYPE",
                    "OCO belowType/stop leg must be STOP_LOSS_LIMIT or TAKE_PROFIT_LIMIT",
                    HttpStatus.BAD_REQUEST);
        }

        SymbolRules rules = symbolCatalog.requireTrading(cmd.symbol());
        // Pre-check both legs before any matching side-effect (LIMIT + stop-limit).
        assertOpenOrderLimits(cmd.accountId(), cmd.symbol().toUpperCase(), rules, 2, 1);

        String limitClientOrderId = resolveLegClientId(cmd.limitClientOrderId(), listClientOrderId, "L");
        String stopClientOrderId = resolveLegClientId(cmd.stopClientOrderId(), listClientOrderId, "S");
        if (limitClientOrderId.equals(stopClientOrderId)) {
            throw new BusinessException(
                    "INVALID_CLIENT_ORDER_ID", "limit and stop clientOrderId must differ", HttpStatus.BAD_REQUEST);
        }
        String aboveTif = resolveOtoTif(aboveType, cmd.aboveTimeInForce());

        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var ps = connection.prepareStatement(
                    """
                    INSERT INTO order_lists (account_id, symbol, list_client_order_id, contingency_type, list_status)
                    VALUES (?, ?, ?, 'OCO', 'EXECUTING')
                    """,
                    new String[] {"id"});
            ps.setObject(1, cmd.accountId());
            ps.setString(2, cmd.symbol().toUpperCase());
            ps.setString(3, listClientOrderId);
            return ps;
        }, keyHolder);
        long listId = keyHolder.getKey().longValue();

        place(new PlaceOrderCommand(
                cmd.userId(),
                cmd.accountId(),
                cmd.symbol(),
                side,
                aboveType,
                aboveTif,
                cmd.price(),
                null,
                cmd.quantity(),
                null,
                limitClientOrderId,
                listId,
                null));
        place(new PlaceOrderCommand(
                cmd.userId(),
                cmd.accountId(),
                cmd.symbol(),
                side,
                stopType,
                "GTC",
                cmd.stopLimitPrice(),
                cmd.stopPrice(),
                cmd.quantity(),
                null,
                stopClientOrderId,
                listId,
                null));

        return requireOrderList(cmd.accountId(), listId);
    }

    /**
     * Binance Spot-style OTO: working LIMIT/LIMIT_MAKER on book; pending stays PENDING_NEW until
     * working fully fills, then pending is activated.
     */
    @Transactional
    public OcoOrderListView placeOto(PlaceOtoCommand cmd) {
        String listClientOrderId = cmd.listClientOrderId() == null ? "" : cmd.listClientOrderId().trim();
        if (listClientOrderId.isEmpty() || listClientOrderId.length() > 64) {
            throw new BusinessException(
                    "INVALID_LIST_CLIENT_ORDER_ID", "listClientOrderId required (max 64)", HttpStatus.BAD_REQUEST);
        }
        assertAccountOwner(cmd.userId(), cmd.accountId());
        OcoOrderListView existing = findListByClientOrderId(cmd.accountId(), listClientOrderId);
        if (existing != null) {
            return existing;
        }

        String workingType = cmd.workingType() == null ? "" : cmd.workingType().trim().toUpperCase();
        if (!"LIMIT".equals(workingType) && !"LIMIT_MAKER".equals(workingType)) {
            throw new BusinessException(
                    "UNSUPPORTED_TYPE",
                    "OTO workingType must be LIMIT or LIMIT_MAKER",
                    HttpStatus.BAD_REQUEST);
        }
        String workingSide = normalizeSide(cmd.workingSide());
        String pendingSide = normalizeSide(cmd.pendingSide());
        String pendingType = cmd.pendingType() == null ? "" : cmd.pendingType().trim().toUpperCase();
        if (!isSupportedOtoPendingType(pendingType)) {
            throw new BusinessException(
                    "UNSUPPORTED_TYPE",
                    "OTO pendingType must be LIMIT, LIMIT_MAKER, STOP_LOSS_LIMIT, or TAKE_PROFIT_LIMIT",
                    HttpStatus.BAD_REQUEST);
        }
        if (cmd.workingQuantity() == null || cmd.workingQuantity().signum() <= 0) {
            throw new BusinessException("INVALID_ORDER", "workingQuantity required", HttpStatus.BAD_REQUEST);
        }
        if (cmd.pendingQuantity() == null || cmd.pendingQuantity().signum() <= 0) {
            throw new BusinessException("INVALID_ORDER", "pendingQuantity required", HttpStatus.BAD_REQUEST);
        }
        if (cmd.workingPrice() == null || cmd.workingPrice().signum() <= 0) {
            throw new BusinessException("INVALID_ORDER", "workingPrice required", HttpStatus.BAD_REQUEST);
        }
        boolean pendingStop = StopTriggerRules.isStopLimitType(pendingType);
        if (pendingStop) {
            if (cmd.pendingStopPrice() == null || cmd.pendingStopPrice().signum() <= 0) {
                throw new BusinessException("STOP_PRICE_REQUIRED", "pendingStopPrice required", HttpStatus.BAD_REQUEST);
            }
            if (cmd.pendingPrice() == null || cmd.pendingPrice().signum() <= 0) {
                throw new BusinessException("INVALID_ORDER", "pendingPrice required for stop-limit", HttpStatus.BAD_REQUEST);
            }
        } else if (cmd.pendingPrice() == null || cmd.pendingPrice().signum() <= 0) {
            throw new BusinessException("INVALID_ORDER", "pendingPrice required", HttpStatus.BAD_REQUEST);
        }

        SymbolRules rules = symbolCatalog.requireTrading(cmd.symbol());
        int algoDelta = pendingStop ? 1 : 0;
        assertOpenOrderLimits(cmd.accountId(), cmd.symbol().toUpperCase(), rules, 2, algoDelta);

        String workingClientOrderId = resolveLegClientId(cmd.workingClientOrderId(), listClientOrderId, "W");
        String pendingClientOrderId = resolveLegClientId(cmd.pendingClientOrderId(), listClientOrderId, "P");
        if (workingClientOrderId.equals(pendingClientOrderId)) {
            throw new BusinessException(
                    "INVALID_CLIENT_ORDER_ID",
                    "working and pending clientOrderId must differ",
                    HttpStatus.BAD_REQUEST);
        }

        String workingTif = resolveOtoTif(workingType, cmd.workingTimeInForce());
        String pendingTif = resolveOtoTif(pendingType, cmd.pendingTimeInForce());

        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var ps = connection.prepareStatement(
                    """
                    INSERT INTO order_lists (account_id, symbol, list_client_order_id, contingency_type, list_status)
                    VALUES (?, ?, ?, 'OTO', 'EXECUTING')
                    """,
                    new String[] {"id"});
            ps.setObject(1, cmd.accountId());
            ps.setString(2, cmd.symbol().toUpperCase());
            ps.setString(3, listClientOrderId);
            return ps;
        }, keyHolder);
        long listId = keyHolder.getKey().longValue();

        // Working first (lower id); pending deferred (PENDING_NEW).
        place(new PlaceOrderCommand(
                cmd.userId(),
                cmd.accountId(),
                cmd.symbol(),
                workingSide,
                workingType,
                workingTif,
                cmd.workingPrice(),
                null,
                cmd.workingQuantity(),
                null,
                workingClientOrderId,
                listId,
                null,
                false));
        // Pending deferred until working fully fills.
        place(new PlaceOrderCommand(
                cmd.userId(),
                cmd.accountId(),
                cmd.symbol(),
                pendingSide,
                pendingType,
                pendingTif,
                cmd.pendingPrice(),
                pendingStop ? cmd.pendingStopPrice() : null,
                cmd.pendingQuantity(),
                null,
                pendingClientOrderId,
                listId,
                null,
                true));

        return requireOrderList(cmd.accountId(), listId);
    }

    /**
     * Binance Spot OPO (One-Pays-the-Other): working BUY on book; pending SELL stays PENDING_NEW
     * with unsized qty until working fully fills, then qty = working executedQty (LOT_SIZE floored).
     */
    @Transactional
    public OcoOrderListView placeOpo(PlaceOpoCommand cmd) {
        String listClientOrderId = cmd.listClientOrderId() == null ? "" : cmd.listClientOrderId().trim();
        if (listClientOrderId.isEmpty() || listClientOrderId.length() > 64) {
            throw new BusinessException(
                    "INVALID_LIST_CLIENT_ORDER_ID", "listClientOrderId required (max 64)", HttpStatus.BAD_REQUEST);
        }
        assertAccountOwner(cmd.userId(), cmd.accountId());
        OcoOrderListView existing = findListByClientOrderId(cmd.accountId(), listClientOrderId);
        if (existing != null) {
            return existing;
        }

        String workingType = cmd.workingType() == null ? "" : cmd.workingType().trim().toUpperCase();
        if (!"LIMIT".equals(workingType) && !"LIMIT_MAKER".equals(workingType)) {
            throw new BusinessException(
                    "UNSUPPORTED_TYPE",
                    "OPO workingType must be LIMIT or LIMIT_MAKER",
                    HttpStatus.BAD_REQUEST);
        }
        String workingSide = normalizeSide(cmd.workingSide());
        String pendingSide = normalizeSide(cmd.pendingSide());
        if (!"BUY".equals(workingSide) || !"SELL".equals(pendingSide)) {
            throw new BusinessException(
                    "INVALID_SIDE",
                    "OPO requires workingSide=BUY and pendingSide=SELL",
                    HttpStatus.BAD_REQUEST);
        }
        String pendingType = cmd.pendingType() == null ? "" : cmd.pendingType().trim().toUpperCase();
        if (!isSupportedOtoPendingType(pendingType)) {
            throw new BusinessException(
                    "UNSUPPORTED_TYPE",
                    "OPO pendingType must be LIMIT, LIMIT_MAKER, STOP_LOSS_LIMIT, or TAKE_PROFIT_LIMIT",
                    HttpStatus.BAD_REQUEST);
        }
        if (cmd.workingQuantity() == null || cmd.workingQuantity().signum() <= 0) {
            throw new BusinessException("INVALID_ORDER", "workingQuantity required", HttpStatus.BAD_REQUEST);
        }
        if (cmd.workingPrice() == null || cmd.workingPrice().signum() <= 0) {
            throw new BusinessException("INVALID_ORDER", "workingPrice required", HttpStatus.BAD_REQUEST);
        }
        boolean pendingStop = StopTriggerRules.isStopLimitType(pendingType);
        if (pendingStop) {
            if (cmd.pendingStopPrice() == null || cmd.pendingStopPrice().signum() <= 0) {
                throw new BusinessException("STOP_PRICE_REQUIRED", "pendingStopPrice required", HttpStatus.BAD_REQUEST);
            }
            if (cmd.pendingPrice() == null || cmd.pendingPrice().signum() <= 0) {
                throw new BusinessException("INVALID_ORDER", "pendingPrice required for stop-limit", HttpStatus.BAD_REQUEST);
            }
        } else if (cmd.pendingPrice() == null || cmd.pendingPrice().signum() <= 0) {
            throw new BusinessException("INVALID_ORDER", "pendingPrice required", HttpStatus.BAD_REQUEST);
        }

        SymbolRules rules = symbolCatalog.requireTrading(cmd.symbol());
        int algoDelta = pendingStop ? 1 : 0;
        assertOpenOrderLimits(cmd.accountId(), cmd.symbol().toUpperCase(), rules, 2, algoDelta);

        // Validate pending prices without qty (qty sized after working fill).
        try {
            PreTradeFilters.canonicalPrice(rules, cmd.pendingPrice());
            if (pendingStop) {
                PreTradeFilters.canonicalPrice(rules, cmd.pendingStopPrice());
            }
        } catch (ArithmeticException ex) {
            throw new BusinessException(
                    "FILTER_FAILURE", "pending price scale incompatible with symbol rules", HttpStatus.BAD_REQUEST);
        }

        String workingClientOrderId = resolveLegClientId(cmd.workingClientOrderId(), listClientOrderId, "W");
        String pendingClientOrderId = resolveLegClientId(cmd.pendingClientOrderId(), listClientOrderId, "P");
        if (workingClientOrderId.equals(pendingClientOrderId)) {
            throw new BusinessException(
                    "INVALID_CLIENT_ORDER_ID",
                    "working and pending clientOrderId must differ",
                    HttpStatus.BAD_REQUEST);
        }

        String workingTif = resolveOtoTif(workingType, cmd.workingTimeInForce());
        String pendingTif = resolveOtoTif(pendingType, cmd.pendingTimeInForce());

        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var ps = connection.prepareStatement(
                    """
                    INSERT INTO order_lists (account_id, symbol, list_client_order_id, contingency_type, list_status)
                    VALUES (?, ?, ?, 'OPO', 'EXECUTING')
                    """,
                    new String[] {"id"});
            ps.setObject(1, cmd.accountId());
            ps.setString(2, cmd.symbol().toUpperCase());
            ps.setString(3, listClientOrderId);
            return ps;
        }, keyHolder);
        long listId = keyHolder.getKey().longValue();

        place(new PlaceOrderCommand(
                cmd.userId(),
                cmd.accountId(),
                cmd.symbol(),
                workingSide,
                workingType,
                workingTif,
                cmd.workingPrice(),
                null,
                cmd.workingQuantity(),
                null,
                workingClientOrderId,
                listId,
                null,
                false));
        placeUnsizedOpoPending(
                cmd.userId(),
                cmd.accountId(),
                cmd.symbol().toUpperCase(),
                pendingSide,
                pendingType,
                pendingTif,
                cmd.pendingPrice(),
                pendingStop ? cmd.pendingStopPrice() : null,
                pendingClientOrderId,
                listId);

        return requireOrderList(cmd.accountId(), listId);
    }

    /**
     * Binance Spot OPOCO: working BUY on book; pendingAbove+pendingBelow unsized SELL OCO pair;
     * both sized from working executedQty with a shared base reservation.
     */
    @Transactional
    public OcoOrderListView placeOpoco(PlaceOpocoCommand cmd) {
        String listClientOrderId = cmd.listClientOrderId() == null ? "" : cmd.listClientOrderId().trim();
        if (listClientOrderId.isEmpty() || listClientOrderId.length() > 64) {
            throw new BusinessException(
                    "INVALID_LIST_CLIENT_ORDER_ID", "listClientOrderId required (max 64)", HttpStatus.BAD_REQUEST);
        }
        assertAccountOwner(cmd.userId(), cmd.accountId());
        OcoOrderListView existing = findListByClientOrderId(cmd.accountId(), listClientOrderId);
        if (existing != null) {
            return existing;
        }

        String workingType = cmd.workingType() == null ? "" : cmd.workingType().trim().toUpperCase();
        if (!"LIMIT".equals(workingType) && !"LIMIT_MAKER".equals(workingType)) {
            throw new BusinessException(
                    "UNSUPPORTED_TYPE",
                    "OPOCO workingType must be LIMIT or LIMIT_MAKER",
                    HttpStatus.BAD_REQUEST);
        }
        String workingSide = normalizeSide(cmd.workingSide());
        String pendingSide = normalizeSide(cmd.pendingSide());
        if (!"BUY".equals(workingSide) || !"SELL".equals(pendingSide)) {
            throw new BusinessException(
                    "INVALID_SIDE",
                    "OPOCO requires workingSide=BUY and pendingSide=SELL",
                    HttpStatus.BAD_REQUEST);
        }

        String aboveType = cmd.pendingAboveType() == null ? "" : cmd.pendingAboveType().trim().toUpperCase();
        if (!"LIMIT".equals(aboveType) && !"LIMIT_MAKER".equals(aboveType)) {
            throw new BusinessException(
                    "UNSUPPORTED_TYPE",
                    "OPOCO pendingAboveType must be LIMIT or LIMIT_MAKER",
                    HttpStatus.BAD_REQUEST);
        }
        String belowType = cmd.pendingBelowType() == null || cmd.pendingBelowType().isBlank()
                ? "STOP_LOSS_LIMIT"
                : cmd.pendingBelowType().trim().toUpperCase();
        if (!StopTriggerRules.isStopLimitType(belowType)) {
            throw new BusinessException(
                    "UNSUPPORTED_TYPE",
                    "OPOCO pendingBelowType must be STOP_LOSS_LIMIT or TAKE_PROFIT_LIMIT",
                    HttpStatus.BAD_REQUEST);
        }

        if (cmd.workingQuantity() == null || cmd.workingQuantity().signum() <= 0) {
            throw new BusinessException("INVALID_ORDER", "workingQuantity required", HttpStatus.BAD_REQUEST);
        }
        if (cmd.workingPrice() == null || cmd.workingPrice().signum() <= 0) {
            throw new BusinessException("INVALID_ORDER", "workingPrice required", HttpStatus.BAD_REQUEST);
        }
        if (cmd.pendingAbovePrice() == null || cmd.pendingAbovePrice().signum() <= 0) {
            throw new BusinessException("INVALID_ORDER", "pendingAbovePrice required", HttpStatus.BAD_REQUEST);
        }
        if (cmd.pendingBelowStopPrice() == null || cmd.pendingBelowStopPrice().signum() <= 0) {
            throw new BusinessException(
                    "STOP_PRICE_REQUIRED", "pendingBelowStopPrice required", HttpStatus.BAD_REQUEST);
        }
        if (cmd.pendingBelowPrice() == null || cmd.pendingBelowPrice().signum() <= 0) {
            throw new BusinessException("INVALID_ORDER", "pendingBelowPrice required", HttpStatus.BAD_REQUEST);
        }

        SymbolRules rules = symbolCatalog.requireTrading(cmd.symbol());
        assertOpenOrderLimits(cmd.accountId(), cmd.symbol().toUpperCase(), rules, 3, 1);

        try {
            PreTradeFilters.canonicalPrice(rules, cmd.pendingAbovePrice());
            PreTradeFilters.canonicalPrice(rules, cmd.pendingBelowPrice());
            PreTradeFilters.canonicalPrice(rules, cmd.pendingBelowStopPrice());
        } catch (ArithmeticException ex) {
            throw new BusinessException(
                    "FILTER_FAILURE", "pending price scale incompatible with symbol rules", HttpStatus.BAD_REQUEST);
        }

        String workingClientOrderId = resolveLegClientId(cmd.workingClientOrderId(), listClientOrderId, "W");
        String aboveClientOrderId = resolveLegClientId(cmd.pendingAboveClientOrderId(), listClientOrderId, "A");
        String belowClientOrderId = resolveLegClientId(cmd.pendingBelowClientOrderId(), listClientOrderId, "B");
        if (workingClientOrderId.equals(aboveClientOrderId)
                || workingClientOrderId.equals(belowClientOrderId)
                || aboveClientOrderId.equals(belowClientOrderId)) {
            throw new BusinessException(
                    "INVALID_CLIENT_ORDER_ID",
                    "working/pendingAbove/pendingBelow clientOrderId must differ",
                    HttpStatus.BAD_REQUEST);
        }

        String workingTif = resolveOtoTif(workingType, cmd.workingTimeInForce());
        String aboveTif = resolveOtoTif(aboveType, cmd.pendingAboveTimeInForce());

        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var ps = connection.prepareStatement(
                    """
                    INSERT INTO order_lists (account_id, symbol, list_client_order_id, contingency_type, list_status)
                    VALUES (?, ?, ?, 'OPOCO', 'EXECUTING')
                    """,
                    new String[] {"id"});
            ps.setObject(1, cmd.accountId());
            ps.setString(2, cmd.symbol().toUpperCase());
            ps.setString(3, listClientOrderId);
            return ps;
        }, keyHolder);
        long listId = keyHolder.getKey().longValue();

        place(new PlaceOrderCommand(
                cmd.userId(),
                cmd.accountId(),
                cmd.symbol(),
                workingSide,
                workingType,
                workingTif,
                cmd.workingPrice(),
                null,
                cmd.workingQuantity(),
                null,
                workingClientOrderId,
                listId,
                null,
                false));
        placeUnsizedOpoPending(
                cmd.userId(),
                cmd.accountId(),
                cmd.symbol().toUpperCase(),
                pendingSide,
                aboveType,
                aboveTif,
                cmd.pendingAbovePrice(),
                null,
                aboveClientOrderId,
                listId);
        placeUnsizedOpoPending(
                cmd.userId(),
                cmd.accountId(),
                cmd.symbol().toUpperCase(),
                pendingSide,
                belowType,
                "GTC",
                cmd.pendingBelowPrice(),
                cmd.pendingBelowStopPrice(),
                belowClientOrderId,
                listId);

        return requireOrderList(cmd.accountId(), listId);
    }

    /**
     * Binance Spot-style OTOCO: working on book; two deferred pending legs form an OCO pair after
     * working fully fills.
     */
    @Transactional
    public OcoOrderListView placeOtoco(PlaceOtocoCommand cmd) {
        String listClientOrderId = cmd.listClientOrderId() == null ? "" : cmd.listClientOrderId().trim();
        if (listClientOrderId.isEmpty() || listClientOrderId.length() > 64) {
            throw new BusinessException(
                    "INVALID_LIST_CLIENT_ORDER_ID", "listClientOrderId required (max 64)", HttpStatus.BAD_REQUEST);
        }
        assertAccountOwner(cmd.userId(), cmd.accountId());
        OcoOrderListView existing = findListByClientOrderId(cmd.accountId(), listClientOrderId);
        if (existing != null) {
            return existing;
        }

        String workingType = cmd.workingType() == null ? "" : cmd.workingType().trim().toUpperCase();
        if (!"LIMIT".equals(workingType) && !"LIMIT_MAKER".equals(workingType)) {
            throw new BusinessException(
                    "UNSUPPORTED_TYPE",
                    "OTOCO workingType must be LIMIT or LIMIT_MAKER",
                    HttpStatus.BAD_REQUEST);
        }
        String workingSide = normalizeSide(cmd.workingSide());
        String pendingSide = normalizeSide(cmd.pendingSide());

        String aboveType = cmd.pendingAboveType() == null ? "" : cmd.pendingAboveType().trim().toUpperCase();
        if (!"LIMIT".equals(aboveType) && !"LIMIT_MAKER".equals(aboveType)) {
            throw new BusinessException(
                    "UNSUPPORTED_TYPE",
                    "OTOCO pendingAboveType must be LIMIT or LIMIT_MAKER",
                    HttpStatus.BAD_REQUEST);
        }
        String belowType = cmd.pendingBelowType() == null || cmd.pendingBelowType().isBlank()
                ? "STOP_LOSS_LIMIT"
                : cmd.pendingBelowType().trim().toUpperCase();
        if (!StopTriggerRules.isStopLimitType(belowType)) {
            throw new BusinessException(
                    "UNSUPPORTED_TYPE",
                    "OTOCO pendingBelowType must be STOP_LOSS_LIMIT or TAKE_PROFIT_LIMIT",
                    HttpStatus.BAD_REQUEST);
        }

        if (cmd.workingQuantity() == null || cmd.workingQuantity().signum() <= 0) {
            throw new BusinessException("INVALID_ORDER", "workingQuantity required", HttpStatus.BAD_REQUEST);
        }
        if (cmd.pendingQuantity() == null || cmd.pendingQuantity().signum() <= 0) {
            throw new BusinessException("INVALID_ORDER", "pendingQuantity required", HttpStatus.BAD_REQUEST);
        }
        if (cmd.workingPrice() == null || cmd.workingPrice().signum() <= 0) {
            throw new BusinessException("INVALID_ORDER", "workingPrice required", HttpStatus.BAD_REQUEST);
        }
        if (cmd.pendingAbovePrice() == null || cmd.pendingAbovePrice().signum() <= 0) {
            throw new BusinessException("INVALID_ORDER", "pendingAbovePrice required", HttpStatus.BAD_REQUEST);
        }
        if (cmd.pendingBelowStopPrice() == null || cmd.pendingBelowStopPrice().signum() <= 0) {
            throw new BusinessException(
                    "STOP_PRICE_REQUIRED", "pendingBelowStopPrice required", HttpStatus.BAD_REQUEST);
        }
        if (cmd.pendingBelowPrice() == null || cmd.pendingBelowPrice().signum() <= 0) {
            throw new BusinessException("INVALID_ORDER", "pendingBelowPrice required", HttpStatus.BAD_REQUEST);
        }

        SymbolRules rules = symbolCatalog.requireTrading(cmd.symbol());
        assertOpenOrderLimits(cmd.accountId(), cmd.symbol().toUpperCase(), rules, 3, 1);

        String workingClientOrderId = resolveLegClientId(cmd.workingClientOrderId(), listClientOrderId, "W");
        String aboveClientOrderId = resolveLegClientId(cmd.pendingAboveClientOrderId(), listClientOrderId, "A");
        String belowClientOrderId = resolveLegClientId(cmd.pendingBelowClientOrderId(), listClientOrderId, "B");
        if (workingClientOrderId.equals(aboveClientOrderId)
                || workingClientOrderId.equals(belowClientOrderId)
                || aboveClientOrderId.equals(belowClientOrderId)) {
            throw new BusinessException(
                    "INVALID_CLIENT_ORDER_ID",
                    "working/pendingAbove/pendingBelow clientOrderId must differ",
                    HttpStatus.BAD_REQUEST);
        }

        String workingTif = resolveOtoTif(workingType, cmd.workingTimeInForce());
        String aboveTif = resolveOtoTif(aboveType, cmd.pendingAboveTimeInForce());

        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var ps = connection.prepareStatement(
                    """
                    INSERT INTO order_lists (account_id, symbol, list_client_order_id, contingency_type, list_status)
                    VALUES (?, ?, ?, 'OTOCO', 'EXECUTING')
                    """,
                    new String[] {"id"});
            ps.setObject(1, cmd.accountId());
            ps.setString(2, cmd.symbol().toUpperCase());
            ps.setString(3, listClientOrderId);
            return ps;
        }, keyHolder);
        long listId = keyHolder.getKey().longValue();

        place(new PlaceOrderCommand(
                cmd.userId(),
                cmd.accountId(),
                cmd.symbol(),
                workingSide,
                workingType,
                workingTif,
                cmd.workingPrice(),
                null,
                cmd.workingQuantity(),
                null,
                workingClientOrderId,
                listId,
                null,
                false));
        place(new PlaceOrderCommand(
                cmd.userId(),
                cmd.accountId(),
                cmd.symbol(),
                pendingSide,
                aboveType,
                aboveTif,
                cmd.pendingAbovePrice(),
                null,
                cmd.pendingQuantity(),
                null,
                aboveClientOrderId,
                listId,
                null,
                true));
        place(new PlaceOrderCommand(
                cmd.userId(),
                cmd.accountId(),
                cmd.symbol(),
                pendingSide,
                belowType,
                "GTC",
                cmd.pendingBelowPrice(),
                cmd.pendingBelowStopPrice(),
                cmd.pendingQuantity(),
                null,
                belowClientOrderId,
                listId,
                null,
                true));

        return requireOrderList(cmd.accountId(), listId);
    }

    @Transactional
    public OcoOrderListView cancelOrderList(UUID userId, UUID accountId, long listId) {
        assertAccountOwner(userId, accountId);
        OcoOrderListView list = requireOrderList(accountId, listId);
        List<Long> openIds = jdbc.query(
                """
                SELECT id FROM orders
                WHERE order_list_id = ? AND status IN ('PENDING_NEW', 'PENDING_TRIGGER', 'NEW', 'PARTIALLY_FILLED')
                ORDER BY id
                FOR UPDATE
                """,
                (rs, i) -> rs.getLong(1),
                listId);
        for (Long orderId : openIds) {
            Map<String, Object> row = loadOrderForUpdate(orderId);
            if (row != null) {
                cancelOneInternal(orderId, row, "canceled order list", false);
            }
        }
        refreshListStatus(listId);
        return requireOrderList(accountId, listId);
    }

    public OcoOrderListView getOrderList(UUID accountId, long listId) {
        return requireOrderList(accountId, listId);
    }

    /**
     * Binance Spot {@code GET /api/v3/orderList}: {@code orderListId} and/or {@code origClientOrderId}
     * (listClientOrderId).
     */
    public OcoOrderListView queryOrderList(UUID accountId, Long orderListId, String origClientOrderId) {
        boolean hasId = orderListId != null;
        boolean hasClient = origClientOrderId != null && !origClientOrderId.isBlank();
        if (!hasId && !hasClient) {
            throw new BusinessException(
                    "ORDER_LIST_ID_REQUIRED",
                    "orderListId or origClientOrderId is required",
                    HttpStatus.BAD_REQUEST);
        }
        if (hasId) {
            OcoOrderListView byId = requireOrderList(accountId, orderListId);
            if (hasClient && !origClientOrderId.trim().equals(byId.listClientOrderId())) {
                throw new BusinessException("ORDER_LIST_NOT_FOUND", "Order list not found", HttpStatus.NOT_FOUND);
            }
            return byId;
        }
        OcoOrderListView byClient = findListByClientOrderId(accountId, origClientOrderId.trim());
        if (byClient == null) {
            throw new BusinessException("ORDER_LIST_NOT_FOUND", "Order list not found", HttpStatus.NOT_FOUND);
        }
        return byClient;
    }

    /** Binance Spot {@code GET /api/v3/openOrderList}: lists still EXECUTING. */
    public List<OcoOrderListView> openOrderLists(UUID accountId) {
        List<Long> ids = jdbc.query(
                """
                SELECT id FROM order_lists
                WHERE account_id = ? AND list_status = 'EXECUTING'
                ORDER BY id DESC
                """,
                (rs, i) -> rs.getLong(1),
                accountId);
        List<OcoOrderListView> out = new java.util.ArrayList<>(ids.size());
        for (Long id : ids) {
            out.add(requireOrderList(accountId, id));
        }
        return out;
    }

    /**
     * Binance Spot {@code GET /api/v3/allOrderList}. {@code fromId} excludes time filters; when both
     * times are present the window is capped at 24h.
     */
    public List<OcoOrderListView> allOrderLists(
            UUID accountId, Long fromId, Long startTime, Long endTime, int limit) {
        int safeLimit = Math.min(Math.max(limit, 1), 1000);
        if (fromId != null && (startTime != null || endTime != null)) {
            throw new BusinessException(
                    "INVALID_PARAMS",
                    "fromId cannot be combined with startTime/endTime",
                    HttpStatus.BAD_REQUEST);
        }
        if (startTime != null && endTime != null) {
            long span = endTime - startTime;
            if (span < 0) {
                throw new BusinessException(
                        "INVALID_TIME", "endTime must be >= startTime", HttpStatus.BAD_REQUEST);
            }
            if (span > 24L * 60 * 60 * 1000) {
                throw new BusinessException(
                        "INVALID_TIME",
                        "startTime/endTime window cannot exceed 24h",
                        HttpStatus.BAD_REQUEST);
            }
        }
        StringBuilder sql = new StringBuilder(
                """
                SELECT id FROM order_lists
                WHERE account_id = ?
                """);
        java.util.List<Object> args = new java.util.ArrayList<>();
        args.add(accountId);
        if (fromId != null) {
            sql.append(" AND id >= ?");
            args.add(fromId);
        }
        if (startTime != null) {
            sql.append(" AND created_at >= ?");
            args.add(java.sql.Timestamp.from(java.time.Instant.ofEpochMilli(startTime)));
        }
        if (endTime != null) {
            sql.append(" AND created_at <= ?");
            args.add(java.sql.Timestamp.from(java.time.Instant.ofEpochMilli(endTime)));
        }
        if (fromId != null) {
            sql.append(" ORDER BY id ASC");
        } else {
            sql.append(" ORDER BY id DESC");
        }
        sql.append(" LIMIT ?");
        args.add(safeLimit);
        List<Long> ids = jdbc.query(sql.toString(), (rs, i) -> rs.getLong(1), args.toArray());
        List<OcoOrderListView> out = new java.util.ArrayList<>(ids.size());
        for (Long id : ids) {
            out.add(requireOrderList(accountId, id));
        }
        return out;
    }

    /**
     * Binance Spot {@code DELETE /api/v3/orderList}: cancel by {@code orderListId} and/or
     * {@code listClientOrderId}.
     */
    public OcoOrderListView cancelOrderListByQuery(
            UUID userId, UUID accountId, Long orderListId, String listClientOrderId) {
        OcoOrderListView target = queryOrderList(
                accountId,
                orderListId,
                listClientOrderId == null || listClientOrderId.isBlank() ? null : listClientOrderId.trim());
        return cancelOrderList(userId, accountId, target.orderListId());
    }

    private void cancelOpenSiblings(long terminalOrderId, long listId) {
        List<Long> openIds = jdbc.query(
                """
                SELECT id FROM orders
                WHERE order_list_id = ? AND id <> ?
                  AND status IN ('PENDING_NEW', 'PENDING_TRIGGER', 'NEW', 'PARTIALLY_FILLED')
                ORDER BY id
                FOR UPDATE
                """,
                (rs, i) -> rs.getLong(1),
                listId,
                terminalOrderId);
        for (Long orderId : openIds) {
            Map<String, Object> row = loadOrderForUpdate(orderId);
            if (row != null) {
                cancelOneInternal(orderId, row, "OCO sibling canceled", false);
            }
        }
    }

    private void handleOtoTerminal(long terminalOrderId, long listId, String status) {
        List<Long> legIds = jdbc.query(
                "SELECT id FROM orders WHERE order_list_id = ? ORDER BY id FOR UPDATE",
                (rs, i) -> rs.getLong(1),
                listId);
        if (legIds.size() < 2) {
            cancelOpenSiblings(terminalOrderId, listId);
            return;
        }
        long workingId = legIds.get(0);
        long pendingId = legIds.get(1);
        if (terminalOrderId == workingId) {
            if ("FILLED".equals(status)) {
                activatePendingOto(pendingId);
            } else {
                Map<String, Object> pending = loadOrderForUpdate(pendingId);
                if (pending != null && OrderStatus.valueOf((String) pending.get("status")).isOpen()) {
                    cancelOneInternal(pendingId, pending, "OTO working terminated", false);
                }
            }
            return;
        }
        if (terminalOrderId == pendingId) {
            Map<String, Object> working = loadOrderForUpdate(workingId);
            if (working != null && OrderStatus.valueOf((String) working.get("status")).isOpen()) {
                cancelOneInternal(workingId, working, "OTO pending terminated", false);
            }
        }
    }

    private void handleOtocoTerminal(long terminalOrderId, long listId, String status) {
        List<Long> legIds = jdbc.query(
                "SELECT id FROM orders WHERE order_list_id = ? ORDER BY id FOR UPDATE",
                (rs, i) -> rs.getLong(1),
                listId);
        if (legIds.size() < 3) {
            cancelOpenSiblings(terminalOrderId, listId);
            return;
        }
        long workingId = legIds.get(0);
        long aboveId = legIds.get(1);
        long belowId = legIds.get(2);

        if (terminalOrderId == workingId) {
            if ("FILLED".equals(status)) {
                activatePendingOto(aboveId);
                activatePendingOto(belowId);
            } else {
                cancelOpenSibling(aboveId, "OTOCO working terminated");
                cancelOpenSibling(belowId, "OTOCO working terminated");
            }
            return;
        }

        // Pending leg terminal: cancel remaining open siblings (other pending and/or working).
        cancelOpenSibling(workingId == terminalOrderId ? -1 : workingId, "OTOCO sibling canceled");
        if (terminalOrderId == aboveId) {
            cancelOpenSibling(belowId, "OTOCO sibling canceled");
        } else if (terminalOrderId == belowId) {
            cancelOpenSibling(aboveId, "OTOCO sibling canceled");
        } else {
            cancelOpenSibling(aboveId, "OTOCO sibling canceled");
            cancelOpenSibling(belowId, "OTOCO sibling canceled");
        }
    }

    private void cancelOpenSibling(long orderId, String reason) {
        if (orderId <= 0) {
            return;
        }
        Map<String, Object> row = loadOrderForUpdate(orderId);
        if (row != null && OrderStatus.valueOf((String) row.get("status")).isOpen()) {
            cancelOneInternal(orderId, row, reason, false);
        }
    }

    /**
     * Persist unsized OPO pending: PENDING_NEW, orig_qty=0, no reservation (funds come from working BUY).
     */
    private void placeUnsizedOpoPending(
            UUID userId,
            UUID accountId,
            String symbol,
            String side,
            String type,
            String tif,
            BigDecimal price,
            BigDecimal stopPrice,
            String clientOrderId,
            long orderListId) {
        OrderView existing = findByClientOrderId(accountId, clientOrderId);
        if (existing != null) {
            return;
        }
        orderCountLimitService.assertCanPlace(accountId);
        SymbolRules rules = symbolCatalog.requireTrading(symbol);
        BigDecimal persistPrice;
        BigDecimal persistStop = null;
        try {
            persistPrice = PreTradeFilters.canonicalPrice(rules, price);
            if (stopPrice != null) {
                persistStop = PreTradeFilters.canonicalPrice(rules, stopPrice);
            }
        } catch (ArithmeticException ex) {
            throw new BusinessException(
                    "FILTER_FAILURE", "pending price scale incompatible with symbol rules", HttpStatus.BAD_REQUEST);
        }
        KeyHolder keyHolder = new GeneratedKeyHolder();
        BigDecimal finalStop = persistStop;
        jdbc.update(connection -> {
            var ps = connection.prepareStatement(
                    """
                    INSERT INTO orders (
                      client_order_id, user_id, account_id, symbol, side, ord_type, tif,
                      price, stop_price, orig_qty, executed_qty, cum_quote, status, reservation_id, mode, triggered,
                      order_list_id, self_trade_prevention_mode, trailing_delta
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, 0, ?, NULL, 'LOCAL', FALSE, ?, ?, NULL)
                    """,
                    new String[] {"id"});
            ps.setString(1, clientOrderId);
            ps.setObject(2, userId);
            ps.setObject(3, accountId);
            ps.setString(4, symbol);
            ps.setString(5, side);
            ps.setString(6, type);
            ps.setString(7, tif);
            ps.setBigDecimal(8, persistPrice);
            ps.setBigDecimal(9, finalStop);
            ps.setString(10, OrderStatus.PENDING_NEW.name());
            ps.setLong(11, orderListId);
            ps.setString(12, SelfTradePreventionMode.normalizeOptional(null));
            return ps;
        }, keyHolder);
        long orderId = keyHolder.getKey().longValue();
        appendEvent(orderId, "CREATED", null, OrderStatus.PENDING_NEW, "opo unsized pending");
        orderCountLimitService.onOrderPlaced(accountId, orderId);
        OrderView view = requireOrder(orderId);
        userDataPublisher.publishExecutionReport(view, "NEW", null, null);
        userDataPublisher.publishAccountPosition(accountId);
    }

    /**
     * Size OPO pending from working BUY executedQty; reserve base; return false if canceled/expired.
     */
    private boolean sizeOpoPendingFromWorking(long pendingId, Map<String, Object> pendingRow) {
        Object listRaw = jdbc.query(
                "SELECT order_list_id FROM orders WHERE id = ?",
                rs -> rs.next() ? rs.getObject(1) : null,
                pendingId);
        if (!(listRaw instanceof Number listNum)) {
            return false;
        }
        long listId = listNum.longValue();
        String contingency = contingencyType(listId);
        if (!"OPO".equals(contingency) && !"OPOCO".equals(contingency)) {
            cancelOneInternal(pendingId, pendingRow, "unsized pending without OPO/OPOCO", false);
            return false;
        }
        Long workingId = jdbc.query(
                "SELECT id FROM orders WHERE order_list_id = ? ORDER BY id LIMIT 1",
                rs -> rs.next() ? rs.getLong(1) : null,
                listId);
        if (workingId == null) {
            cancelOneInternal(pendingId, pendingRow, "OPO working missing", false);
            return false;
        }
        BigDecimal executed = jdbc.query(
                "SELECT executed_qty FROM orders WHERE id = ?",
                rs -> rs.next() ? rs.getBigDecimal(1) : null,
                workingId);
        if (executed == null || executed.signum() <= 0) {
            cancelOneInternal(pendingId, pendingRow, "OPO working fill empty", false);
            return false;
        }
        String symbol = (String) pendingRow.get("symbol");
        SymbolRules rules = symbolCatalog.requireTrading(symbol);
        BigDecimal step = rules.qtyStep();
        BigDecimal floored = executed.divideToIntegralValue(step).multiply(step).setScale(rules.qtyScale(), RoundingMode.DOWN);
        if (floored.compareTo(rules.minQty()) < 0) {
            cancelOneInternal(pendingId, pendingRow, "OPO pending below minQty after LOT_SIZE", false);
            return false;
        }
        BigDecimal price = (BigDecimal) pendingRow.get("price");
        BigDecimal notional = price.multiply(floored).setScale(rules.priceScale(), RoundingMode.HALF_UP);
        if (notional.compareTo(rules.minNotional()) < 0) {
            cancelOneInternal(pendingId, pendingRow, "OPO pending below minNotional after sizing", false);
            return false;
        }
        UUID accountId = (UUID) pendingRow.get("account_id");
        String clientOrderId = jdbc.query(
                "SELECT client_order_id FROM orders WHERE id = ?",
                rs -> rs.next() ? rs.getString(1) : ("opo-p-" + pendingId),
                pendingId);

        // OPOCO: both pending SELLs share one base reservation (received qty is singular).
        UUID reservationId = null;
        if ("OPOCO".equals(contingency)) {
            Object shared = jdbc.query(
                    """
                    SELECT reservation_id FROM orders
                    WHERE order_list_id = ? AND id <> ? AND reservation_id IS NOT NULL
                    ORDER BY id LIMIT 1
                    """,
                    rs -> rs.next() ? rs.getObject(1) : null,
                    listId,
                    pendingId);
            if (shared instanceof UUID u) {
                reservationId = u;
            }
        }
        if (reservationId == null) {
            String reserveKey = "order-reserve:" + accountId + ":" + ("OPOCO".equals(contingency)
                    ? ("opoco-shared:" + listId)
                    : clientOrderId);
            var reservation = ledgerService.reserve(
                    accountId,
                    rules.baseAsset(),
                    floored,
                    "ORDER",
                    clientOrderId,
                    reserveKey);
            reservationId = reservation.reservationId();
        }
        jdbc.update(
                """
                UPDATE orders
                SET orig_qty = ?, reservation_id = ?, updated_at = NOW()
                WHERE id = ? AND status = 'PENDING_NEW'
                """,
                floored,
                reservationId,
                pendingId);
        appendEvent(pendingId, "SIZED", OrderStatus.PENDING_NEW, OrderStatus.PENDING_NEW, "opo qty=" + floored);
        return true;
    }

    /** Activate OTO pending leg after working fully fills. */
    private void activatePendingOto(long orderId) {
        Map<String, Object> row = jdbc.query(
                """
                SELECT id, account_id, symbol, side, ord_type, tif, price, stop_price, orig_qty,
                       status, reservation_id, self_trade_prevention_mode, iceberg_qty
                FROM orders WHERE id = ? FOR UPDATE
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    Map<String, Object> m = new HashMap<>();
                    m.put("id", rs.getLong("id"));
                    m.put("account_id", rs.getObject("account_id"));
                    m.put("symbol", rs.getString("symbol"));
                    m.put("side", rs.getString("side"));
                    m.put("ord_type", rs.getString("ord_type"));
                    m.put("tif", rs.getString("tif"));
                    m.put("price", rs.getBigDecimal("price"));
                    m.put("stop_price", rs.getBigDecimal("stop_price"));
                    m.put("orig_qty", rs.getBigDecimal("orig_qty"));
                    m.put("status", rs.getString("status"));
                    m.put("reservation_id", rs.getObject("reservation_id"));
                    m.put("self_trade_prevention_mode", rs.getString("self_trade_prevention_mode"));
                    m.put("iceberg_qty", rs.getBigDecimal("iceberg_qty"));
                    return m;
                },
                orderId);
        if (row == null || !OrderStatus.PENDING_NEW.name().equals(row.get("status"))) {
            return;
        }
        BigDecimal origQty = (BigDecimal) row.get("orig_qty");
        if (origQty == null || origQty.signum() <= 0) {
            if (!sizeOpoPendingFromWorking(orderId, row)) {
                return;
            }
            // Reload after sizing + reserve.
            row = jdbc.query(
                    """
                    SELECT id, account_id, symbol, side, ord_type, tif, price, stop_price, orig_qty,
                           status, reservation_id, self_trade_prevention_mode, iceberg_qty
                    FROM orders WHERE id = ? FOR UPDATE
                    """,
                    rs -> {
                        if (!rs.next()) {
                            return null;
                        }
                        Map<String, Object> m = new HashMap<>();
                        m.put("id", rs.getLong("id"));
                        m.put("account_id", rs.getObject("account_id"));
                        m.put("symbol", rs.getString("symbol"));
                        m.put("side", rs.getString("side"));
                        m.put("ord_type", rs.getString("ord_type"));
                        m.put("tif", rs.getString("tif"));
                        m.put("price", rs.getBigDecimal("price"));
                        m.put("stop_price", rs.getBigDecimal("stop_price"));
                        m.put("orig_qty", rs.getBigDecimal("orig_qty"));
                        m.put("status", rs.getString("status"));
                        m.put("reservation_id", rs.getObject("reservation_id"));
                        m.put("self_trade_prevention_mode", rs.getString("self_trade_prevention_mode"));
                        m.put("iceberg_qty", rs.getBigDecimal("iceberg_qty"));
                        return m;
                    },
                    orderId);
            if (row == null || !OrderStatus.PENDING_NEW.name().equals(row.get("status"))) {
                return;
            }
        }
        String type = (String) row.get("ord_type");
        if (StopTriggerRules.isStopLimitType(type) || StopTriggerRules.isStopMarketType(type)) {
            transition(orderId, OrderStatus.PENDING_NEW, OrderStatus.PENDING_TRIGGER, "OTO pending armed");
            OrderView view = requireOrder(orderId);
            userDataPublisher.publishExecutionReport(view, "NEW", null, null);
            BigDecimal last = lastTradePrice((String) row.get("symbol"));
            if (last != null) {
                activateOne(orderId, last);
            }
            return;
        }

        transition(orderId, OrderStatus.PENDING_NEW, OrderStatus.NEW, "OTO pending released");
        String matchType = "LIMIT_MAKER".equals(type) ? "LIMIT" : type;
        String tif = "LIMIT_MAKER".equals(type) ? "GTX" : (String) row.get("tif");
        MatchResultDto match = matchingClient.place(new MatchingClient.PlaceRequest(
                (String) row.get("symbol"),
                orderId,
                (UUID) row.get("account_id"),
                (String) row.get("side"),
                (BigDecimal) row.get("price"),
                (BigDecimal) row.get("orig_qty"),
                tif,
                matchType,
                null,
                (String) row.get("self_trade_prevention_mode"),
                (BigDecimal) row.get("iceberg_qty")));
        persistPreventedMatches((String) row.get("symbol"), match);
        applyExpiredMakersFromStp(match);
        applyStpDecrementsToOpenMakers(match);
        if (match.trades() != null) {
            for (TradeDto trade : match.trades()) {
                clearingService.applyTrade(trade);
            }
        }
        if (Boolean.TRUE.equals(match.expired())) {
            expireRemaining(orderId, (UUID) row.get("reservation_id"), tif);
        }
        OrderView view = requireOrder(orderId);
        boolean hadTrades = match.trades() != null && !match.trades().isEmpty();
        if (!hadTrades && !"EXPIRED".equals(view.status()) && !"EXPIRED_IN_MATCH".equals(view.status()) && !"CANCELED".equals(view.status())) {
            userDataPublisher.publishExecutionReport(view, "NEW", null, null);
            events.publishEvent(new BookChangedEvent((String) row.get("symbol")));
        }
        userDataPublisher.publishAccountPosition((UUID) row.get("account_id"));
    }

    private String contingencyType(long listId) {
        return jdbc.query(
                "SELECT contingency_type FROM order_lists WHERE id = ?",
                rs -> rs.next() ? rs.getString(1) : null,
                listId);
    }

    private static String normalizeSide(String side) {
        String s = side == null ? "" : side.trim().toUpperCase();
        if (!"BUY".equals(s) && !"SELL".equals(s)) {
            throw new BusinessException("INVALID_SIDE", "side must be BUY or SELL", HttpStatus.BAD_REQUEST);
        }
        return s;
    }

    private static boolean isSupportedOtoPendingType(String type) {
        return "LIMIT".equals(type)
                || "LIMIT_MAKER".equals(type)
                || "STOP_LOSS_LIMIT".equals(type)
                || "TAKE_PROFIT_LIMIT".equals(type);
    }

    private static String resolveOtoTif(String type, String requested) {
        if ("LIMIT_MAKER".equals(type)) {
            return "GTX";
        }
        if (requested == null || requested.isBlank()) {
            return "GTC";
        }
        String tif = requested.trim().toUpperCase();
        if (!"GTC".equals(tif) && !"IOC".equals(tif) && !"FOK".equals(tif)) {
            throw new BusinessException(
                    "UNSUPPORTED_TIF", "timeInForce must be GTC, IOC, or FOK", HttpStatus.BAD_REQUEST);
        }
        return tif;
    }

    private OrderView cancelOneInternal(
            long orderId, Map<String, Object> row, String reason, boolean publishTerminal) {
        OrderStatus current = OrderStatus.valueOf((String) row.get("status"));
        if (current == OrderStatus.CANCELED) {
            return requireOrder(orderId);
        }
        if (!current.canTransitionTo(OrderStatus.CANCELED)) {
            throw new BusinessException(
                    "ORDER_FINISHED", "Order cannot be canceled from status " + current, HttpStatus.CONFLICT);
        }

        boolean wasOnBook =
                current != OrderStatus.PENDING_TRIGGER && current != OrderStatus.PENDING_NEW;
        if (wasOnBook) {
            matchingClient.cancel(new MatchingClient.CancelRequest((String) row.get("symbol"), orderId));
        }

        UUID reservationId = (UUID) row.get("reservation_id");
        if (reservationId != null) {
            // OPOCO shared freeze: detach siblings before release so they do not double-release.
            jdbc.update(
                    """
                    UPDATE orders SET reservation_id = NULL, updated_at = NOW()
                    WHERE reservation_id = ? AND id <> ? AND status IN ('PENDING_NEW','PENDING_TRIGGER','NEW','PARTIALLY_FILLED')
                    """,
                    reservationId,
                    orderId);
            ledgerService.release(reservationId, "order-release:" + orderId);
        }

        transition(orderId, current, OrderStatus.CANCELED, reason);
        OrderView view = requireOrder(orderId);
        userDataPublisher.publishExecutionReport(view, "CANCELED", null, null);
        userDataPublisher.publishAccountPosition(view.accountId());
        if (publishTerminal) {
            publishTerminalIfListed(view, OrderStatus.CANCELED.name());
        }
        if (wasOnBook) {
            events.publishEvent(new BookChangedEvent(view.symbol()));
        }
        return view;
    }

    private void publishTerminalIfListed(OrderView view, String status) {
        if (view == null || view.orderListIdRaw() == null) {
            return;
        }
        events.publishEvent(new OrderTerminalEvent(view.orderId(), status, view.orderListIdRaw()));
    }

    private void refreshListStatus(long listId) {
        Integer open = jdbc.query(
                """
                SELECT 1 FROM orders
                WHERE order_list_id = ? AND status IN ('PENDING_NEW', 'PENDING_TRIGGER', 'NEW', 'PARTIALLY_FILLED')
                LIMIT 1
                """,
                rs -> rs.next() ? 1 : null,
                listId);
        if (open == null) {
            jdbc.update(
                    "UPDATE order_lists SET list_status = 'ALL_DONE', updated_at = NOW() WHERE id = ? AND list_status <> 'ALL_DONE'",
                    listId);
        }
    }

    private Map<String, Object> loadOrderForUpdate(long orderId) {
        return jdbc.query(
                """
                SELECT id, status, reservation_id, account_id, symbol, side, price, orig_qty, executed_qty,
                       prevented_qty, order_list_id
                FROM orders WHERE id = ? FOR UPDATE
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    Map<String, Object> m = new HashMap<>();
                    m.put("id", rs.getLong("id"));
                    m.put("status", rs.getString("status"));
                    m.put("reservation_id", rs.getObject("reservation_id"));
                    m.put("account_id", rs.getObject("account_id"));
                    m.put("symbol", rs.getString("symbol"));
                    m.put("side", rs.getString("side"));
                    m.put("price", rs.getBigDecimal("price"));
                    m.put("orig_qty", rs.getBigDecimal("orig_qty"));
                    m.put("executed_qty", rs.getBigDecimal("executed_qty"));
                    m.put("prevented_qty", rs.getBigDecimal("prevented_qty"));
                    m.put("order_list_id", rs.getObject("order_list_id"));
                    return m;
                },
                orderId);
    }

    private static String resolveLegClientId(String explicit, String listClientOrderId, String suffix) {
        if (explicit != null && !explicit.isBlank()) {
            String v = explicit.trim();
            if (v.length() > 64) {
                throw new BusinessException(
                        "INVALID_CLIENT_ORDER_ID", "clientOrderId max 64", HttpStatus.BAD_REQUEST);
            }
            return v;
        }
        String generated = listClientOrderId + "-" + suffix;
        if (generated.length() > 64) {
            generated = generated.substring(0, 64);
        }
        return generated;
    }

    private OcoOrderListView findListByClientOrderId(UUID accountId, String listClientOrderId) {
        Long id = jdbc.query(
                "SELECT id FROM order_lists WHERE account_id = ? AND list_client_order_id = ?",
                rs -> rs.next() ? rs.getLong(1) : null,
                accountId,
                listClientOrderId);
        return id == null ? null : loadOrderList(accountId, id);
    }

    private OcoOrderListView requireOrderList(UUID accountId, long listId) {
        OcoOrderListView view = loadOrderList(accountId, listId);
        if (view == null) {
            throw new BusinessException("ORDER_LIST_NOT_FOUND", "Order list not found", HttpStatus.NOT_FOUND);
        }
        return view;
    }

    private OcoOrderListView loadOrderList(UUID accountId, long listId) {
        Map<String, Object> head = jdbc.query(
                """
                SELECT id, list_client_order_id, symbol, contingency_type, list_status
                FROM order_lists WHERE id = ? AND account_id = ?
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    Map<String, Object> m = new HashMap<>();
                    m.put("id", rs.getLong("id"));
                    m.put("list_client_order_id", rs.getString("list_client_order_id"));
                    m.put("symbol", rs.getString("symbol"));
                    m.put("contingency_type", rs.getString("contingency_type"));
                    m.put("list_status", rs.getString("list_status"));
                    return m;
                },
                listId,
                accountId);
        if (head == null) {
            return null;
        }
        List<OrderView> orders = jdbc.query(
                "SELECT * FROM orders WHERE order_list_id = ? ORDER BY id",
                this::mapOrder,
                listId);
        return new OcoOrderListView(
                (Long) head.get("id"),
                (String) head.get("list_client_order_id"),
                (String) head.get("symbol"),
                (String) head.get("contingency_type"),
                (String) head.get("list_status"),
                orders);
    }

    public List<OrderView> listOpen(UUID accountId) {
        return listOpen(accountId, null, null, null);
    }

    /** Open orders query (optional symbol / side). */
    public List<OrderView> listOpen(UUID accountId, String symbol, String side) {
        return listOpen(accountId, symbol, side, null);
    }

    /** Open orders query (optional symbol / side / type). */
    public List<OrderView> listOpen(UUID accountId, String symbol, String side, String type) {
        String sym = symbol == null || symbol.isBlank() ? null : symbol.trim().toUpperCase();
        String sd = OpenOrderSide.normalizeOptional(side);
        String tp = OpenOrderType.normalizeOptional(type);
        StringBuilder sql = new StringBuilder(
                """
                SELECT * FROM orders
                WHERE account_id = ?
                  AND status IN ('PENDING_NEW', 'PENDING_TRIGGER', 'NEW', 'PARTIALLY_FILLED')
                """);
        java.util.List<Object> args = new java.util.ArrayList<>();
        args.add(accountId);
        appendOpenOrderFilters(sql, args, sym, sd, tp);
        sql.append(" ORDER BY id DESC");
        return jdbc.query(sql.toString(), this::mapOrder, args.toArray());
    }

    public List<OrderView> listHistory(UUID accountId, int limit) {
        return listHistory(accountId, null, null, null, null, limit);
    }

    /**
     * Binance Spot {@code GET /api/v3/allOrders}: optional symbol / orderId / startTime / endTime.
     * When {@code orderId} is set, returns orders with {@code id >= orderId} ascending; otherwise
     * newest first. Time window capped at 24h when both bounds are present.
     */
    public List<OrderView> listHistory(
            UUID accountId,
            String symbol,
            Long orderId,
            Long startTime,
            Long endTime,
            int limit) {
        int safeLimit = Math.min(Math.max(limit, 1), 1000);
        String sym = symbol == null || symbol.isBlank() ? null : symbol.trim().toUpperCase();
        if (startTime != null && endTime != null) {
            long span = endTime - startTime;
            if (span < 0) {
                throw new BusinessException(
                        "INVALID_TIME", "endTime must be >= startTime", HttpStatus.BAD_REQUEST);
            }
            if (span > 24L * 60 * 60 * 1000) {
                throw new BusinessException(
                        "INVALID_TIME",
                        "startTime/endTime window cannot exceed 24h",
                        HttpStatus.BAD_REQUEST);
            }
        }
        StringBuilder sql = new StringBuilder(
                """
                SELECT * FROM orders
                WHERE account_id = ?
                """);
        java.util.List<Object> args = new java.util.ArrayList<>();
        args.add(accountId);
        if (sym != null) {
            sql.append(" AND symbol = ?");
            args.add(sym);
        }
        if (orderId != null) {
            sql.append(" AND id >= ?");
            args.add(orderId);
        }
        if (startTime != null) {
            sql.append(" AND created_at >= ?");
            args.add(java.sql.Timestamp.from(java.time.Instant.ofEpochMilli(startTime)));
        }
        if (endTime != null) {
            sql.append(" AND created_at <= ?");
            args.add(java.sql.Timestamp.from(java.time.Instant.ofEpochMilli(endTime)));
        }
        if (orderId != null) {
            sql.append(" ORDER BY id ASC");
        } else {
            sql.append(" ORDER BY id DESC");
        }
        sql.append(" LIMIT ?");
        args.add(safeLimit);
        return jdbc.query(sql.toString(), this::mapOrder, args.toArray());
    }

    public OrderView get(UUID accountId, long orderId) {
        OrderView view = jdbc.query(
                "SELECT * FROM orders WHERE id = ? AND account_id = ?",
                rs -> rs.next() ? mapOrder(rs, 0) : null,
                orderId,
                accountId);
        if (view == null) {
            throw new BusinessException("ORDER_NOT_FOUND", "Order not found", HttpStatus.NOT_FOUND);
        }
        return view;
    }

    /**
     * Binance Spot {@code GET /api/v3/order}: require {@code symbol} and either {@code orderId}
     * or {@code origClientOrderId}. When both IDs are sent, orderId is loaded first and must match
     * the client id.
     */
    public OrderView query(UUID accountId, String symbol, Long orderId, String origClientOrderId) {
        if (symbol == null || symbol.isBlank()) {
            throw new BusinessException("SYMBOL_REQUIRED", "symbol is required", HttpStatus.BAD_REQUEST);
        }
        String sym = symbol.trim().toUpperCase();
        boolean hasOrderId = orderId != null;
        boolean hasClientId = origClientOrderId != null && !origClientOrderId.isBlank();
        if (!hasOrderId && !hasClientId) {
            throw new BusinessException(
                    "ORDER_ID_REQUIRED",
                    "orderId or origClientOrderId is required",
                    HttpStatus.BAD_REQUEST);
        }
        if (hasOrderId) {
            OrderView view = get(accountId, orderId);
            if (!sym.equalsIgnoreCase(view.symbol())) {
                throw new BusinessException("ORDER_NOT_FOUND", "Order not found", HttpStatus.NOT_FOUND);
            }
            if (hasClientId && !origClientOrderId.trim().equals(view.clientOrderId())) {
                throw new BusinessException(
                        "ORDER_ID_MISMATCH",
                        "orderId and origClientOrderId do not refer to the same order",
                        HttpStatus.BAD_REQUEST);
            }
            return view;
        }
        OrderView view = findByClientOrderId(accountId, origClientOrderId.trim());
        if (view == null || !sym.equalsIgnoreCase(view.symbol())) {
            throw new BusinessException("ORDER_NOT_FOUND", "Order not found", HttpStatus.NOT_FOUND);
        }
        return view;
    }

    private void transition(long orderId, OrderStatus from, OrderStatus to, String payload) {
        if (!from.canTransitionTo(to)) {
            throw new BusinessException("INVALID_STATE", "Illegal transition " + from + " -> " + to, HttpStatus.CONFLICT);
        }
        int updated = jdbc.update(
                """
                UPDATE orders SET status = ?, version = version + 1, updated_at = NOW()
                WHERE id = ? AND status = ?
                """,
                to.name(),
                orderId,
                from.name());
        if (updated != 1) {
            throw new BusinessException("ORDER_CONFLICT", "Order status changed concurrently", HttpStatus.CONFLICT);
        }
        appendEvent(orderId, "STATUS", from, to, payload);
    }

    private void appendEvent(long orderId, String eventType, OrderStatus from, OrderStatus to, String payload) {
        jdbc.update(
                """
                INSERT INTO order_events (order_id, event_type, from_status, to_status, payload)
                VALUES (?, ?, ?, ?, ?)
                """,
                orderId,
                eventType,
                from == null ? null : from.name(),
                to.name(),
                payload);
    }

    private OrderView findByClientOrderId(UUID accountId, String clientOrderId) {
        return jdbc.query(
                "SELECT * FROM orders WHERE account_id = ? AND client_order_id = ?",
                rs -> rs.next() ? mapOrder(rs, 0) : null,
                accountId,
                clientOrderId);
    }

    private OrderView requireOrder(long orderId) {
        OrderView view = jdbc.query("SELECT * FROM orders WHERE id = ?", rs -> rs.next() ? mapOrder(rs, 0) : null, orderId);
        if (view == null) {
            throw new BusinessException("ORDER_NOT_FOUND", "Order not found", HttpStatus.NOT_FOUND);
        }
        return view;
    }

    private void assertAccountOwner(UUID userId, UUID accountId) {
        Integer ok = jdbc.query(
                """
                SELECT 1 FROM accounts
                WHERE id = ? AND user_id = ? AND account_type = 'SPOT' AND mode = 'LOCAL' AND status = 'ACTIVE'
                """,
                rs -> rs.next() ? 1 : null,
                accountId,
                userId);
        if (ok == null) {
            throw new BusinessException("ACCOUNT_INVALID", "Active LOCAL SPOT account required", HttpStatus.BAD_REQUEST);
        }
    }


    private static BigDecimal readPreventedQty(ResultSet rs) {
        try {
            BigDecimal v = rs.getBigDecimal("prevented_qty");
            return v == null ? BigDecimal.ZERO : v;
        } catch (SQLException ignored) {
            return BigDecimal.ZERO;
        }
    }

    private OrderView mapOrder(ResultSet rs, int rowNum) throws SQLException {
        BigDecimal stop = null;
        try {
            stop = rs.getBigDecimal("stop_price");
        } catch (SQLException ignored) {
            // older rows / projections without column
        }
        Long listId = null;
        try {
            Object raw = rs.getObject("order_list_id");
            if (raw instanceof Number n) {
                listId = n.longValue();
            }
        } catch (SQLException ignored) {
            // pre-V12 projections
        }
        Long trailingDelta = null;
        try {
            Object raw = rs.getObject("trailing_delta");
            if (raw instanceof Number n) {
                trailingDelta = n.longValue();
            }
        } catch (SQLException ignored) {
            // pre-V21 projections
        }
        BigDecimal icebergQty = null;
        try {
            icebergQty = rs.getBigDecimal("iceberg_qty");
        } catch (SQLException ignored) {
            // pre-V24 projections
        }
        Long goodTillDate = null;
        try {
            OffsetDateTime gtd = rs.getObject("good_till_date", OffsetDateTime.class);
            if (gtd != null) {
                goodTillDate = gtd.toInstant().toEpochMilli();
            }
        } catch (SQLException ignored) {
            // pre-V25 projections
        }
        boolean usedSor = false;
        String workingFloor = null;
        try {
            usedSor = rs.getBoolean("used_sor");
            if (rs.wasNull()) {
                usedSor = false;
            }
            workingFloor = rs.getString("working_floor");
        } catch (SQLException ignored) {
            // pre-V30 projections
        }
        return new OrderView(
                rs.getLong("id"),
                rs.getString("client_order_id"),
                (UUID) rs.getObject("account_id"),
                rs.getString("symbol"),
                rs.getString("side"),
                rs.getString("ord_type"),
                rs.getString("tif"),
                rs.getBigDecimal("price"),
                stop,
                trailingDelta,
                icebergQty,
                goodTillDate,
                rs.getBigDecimal("orig_qty"),
                rs.getBigDecimal("executed_qty"),
                readPreventedQty(rs),
                rs.getBigDecimal("cum_quote"),
                rs.getString("status"),
                (UUID) rs.getObject("reservation_id"),
                rs.getString("mode"),
                listId,
                rs.getObject("created_at", OffsetDateTime.class),
                rs.getObject("updated_at", OffsetDateTime.class),
                usedSor,
                workingFloor);
    }
}
