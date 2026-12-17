package com.exchange.core.clearing;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.common.ratelimit.OrderCountLimitService;
import com.exchange.core.ledger.service.LedgerService;
import com.exchange.core.market.LastPriceUpdatedEvent;
import com.exchange.core.matching.MatchingClient.TradeDto;
import com.exchange.core.order.domain.OrderStatus;
import com.exchange.core.order.domain.OrderTerminalEvent;
import com.exchange.core.order.domain.OrderView;
import com.exchange.core.outbox.OutboxService;
import com.exchange.core.userdata.UserDataPublisher;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClearingService {

    private static final Logger log = LoggerFactory.getLogger(ClearingService.class);

    private final JdbcTemplate jdbc;
    private final LedgerService ledgerService;
    private final OutboxService outboxService;
    private final UserDataPublisher userDataPublisher;
    private final ApplicationEventPublisher events;
    private final OrderCountLimitService orderCountLimitService;

    public ClearingService(
            JdbcTemplate jdbc,
            LedgerService ledgerService,
            OutboxService outboxService,
            UserDataPublisher userDataPublisher,
            ApplicationEventPublisher events,
            OrderCountLimitService orderCountLimitService) {
        this.jdbc = jdbc;
        this.ledgerService = ledgerService;
        this.outboxService = outboxService;
        this.userDataPublisher = userDataPublisher;
        this.events = events;
        this.orderCountLimitService = orderCountLimitService;
    }

    @Transactional
    public void applyTrade(TradeDto trade) {
        Integer exists = jdbc.query(
                "SELECT 1 FROM trades WHERE trade_id = ?",
                rs -> rs.next() ? 1 : null,
                trade.tradeId());
        if (exists != null) {
            // Idempotent replay only when both legs already moved. Same tradeId with NEW legs
            // means matching seq/epoch collided with an older row — never silently skip.
            Map<String, Object> maker = requireOrder(trade.makerOrderId());
            Map<String, Object> taker = requireOrder(trade.takerOrderId());
            BigDecimal makerExec = (BigDecimal) maker.get("executed_qty");
            BigDecimal takerExec = (BigDecimal) taker.get("executed_qty");
            if (makerExec.signum() > 0 && takerExec.signum() > 0) {
                return;
            }
            log.error(
                    "TRADE_ID_COLLISION tradeId={} maker={} taker={} makerExec={} takerExec={}",
                    trade.tradeId(),
                    trade.makerOrderId(),
                    trade.takerOrderId(),
                    makerExec,
                    takerExec);
            throw new BusinessException(
                    "TRADE_ID_COLLISION",
                    "tradeId already settled for different orders; matching epoch/seq diverged from ledger",
                    HttpStatus.CONFLICT);
        }

        Map<String, Object> maker = requireOrder(trade.makerOrderId());
        Map<String, Object> taker = requireOrder(trade.takerOrderId());
        Map<String, Object> symbol = requireSymbol(trade.symbol());

        String base = (String) symbol.get("base_asset");
        String quote = (String) symbol.get("quote_asset");
        int quoteScale = ((Number) symbol.get("price_scale")).intValue();
        int takerFeeBps = ((Number) symbol.get("taker_fee_bps")).intValue();
        int makerFeeBps = ((Number) symbol.get("maker_fee_bps")).intValue();

        BigDecimal quoteAmount = ClearingFees.quoteAmount(trade.price(), trade.qty(), quoteScale);
        boolean takerIsBuy = "BUY".equalsIgnoreCase(trade.takerSide());

        Map<String, Object> buyOrder = takerIsBuy ? taker : maker;
        Map<String, Object> sellOrder = takerIsBuy ? maker : taker;
        int buyFeeBps = takerIsBuy ? takerFeeBps : makerFeeBps;
        int sellFeeBps = takerIsBuy ? makerFeeBps : takerFeeBps;
        BigDecimal buyFee = ClearingFees.feeFromNotional(quoteAmount, buyFeeBps, quoteScale);
        BigDecimal sellFee = ClearingFees.feeFromNotional(quoteAmount, sellFeeBps, quoteScale);
        BigDecimal makerFee = takerIsBuy ? sellFee : buyFee;
        BigDecimal takerFee = takerIsBuy ? buyFee : sellFee;

        ledgerService.settleBuyFromReservation(
                (UUID) buyOrder.get("reservation_id"),
                (UUID) buyOrder.get("account_id"),
                base,
                quote,
                trade.qty(),
                quoteAmount,
                buyFee,
                trade.tradeId());
        ledgerService.settleSellFromReservation(
                (UUID) sellOrder.get("reservation_id"),
                (UUID) sellOrder.get("account_id"),
                base,
                quote,
                trade.qty(),
                quoteAmount,
                sellFee,
                trade.tradeId());

        applyFill(trade.makerOrderId(), trade.qty(), quoteAmount, trade.tradeId(), trade.price());
        applyFill(trade.takerOrderId(), trade.qty(), quoteAmount, trade.tradeId(), trade.price());

        jdbc.update(
                """
                INSERT INTO trades (
                  trade_id, symbol, price, qty, maker_order_id, taker_order_id,
                  maker_account_id, taker_account_id, taker_side, sequence_id,
                  maker_fee, taker_fee, fee_asset
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                trade.tradeId(),
                trade.symbol(),
                trade.price(),
                trade.qty(),
                trade.makerOrderId(),
                trade.takerOrderId(),
                trade.makerAccountId(),
                trade.takerAccountId(),
                trade.takerSide(),
                trade.sequenceId(),
                makerFee,
                takerFee,
                quote);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tradeId", trade.tradeId());
        payload.put("symbol", trade.symbol());
        payload.put("price", trade.price());
        payload.put("qty", trade.qty());
        payload.put("quoteQty", quoteAmount);
        payload.put("makerOrderId", trade.makerOrderId());
        payload.put("takerOrderId", trade.takerOrderId());
        payload.put("takerSide", trade.takerSide());
        payload.put("sequenceId", trade.sequenceId());
        payload.put("isBuyerMaker", !takerIsBuy);
        payload.put("source", "LOCAL");
        outboxService.enqueue("TRADE", trade.tradeId(), "TRADE_SETTLED", payload);
        events.publishEvent(new LastPriceUpdatedEvent(trade.symbol(), trade.price()));
    }

    private void applyFill(long orderId, BigDecimal qty, BigDecimal quoteAmount, String tradeId, BigDecimal price) {
        Map<String, Object> order = requireOrder(orderId);
        BigDecimal priorExecuted = (BigDecimal) order.get("executed_qty");
        BigDecimal executed = priorExecuted.add(qty);
        BigDecimal cumQuote = ((BigDecimal) order.get("cum_quote")).add(quoteAmount);
        BigDecimal orig = (BigDecimal) order.get("orig_qty");
        if (executed.compareTo(orig) > 0) {
            throw new BusinessException("OVERFILL", "executedQty exceeds origQty", HttpStatus.CONFLICT);
        }
        OrderStatus from = OrderStatus.valueOf((String) order.get("status"));
        OrderStatus to = executed.compareTo(orig) == 0 ? OrderStatus.FILLED : OrderStatus.PARTIALLY_FILLED;
        if (!from.canTransitionTo(to) && from != to) {
            throw new BusinessException("INVALID_STATE", "Cannot transition " + from + " -> " + to, HttpStatus.CONFLICT);
        }
        if (priorExecuted.signum() == 0 && executed.signum() > 0) {
            UUID accountId = (UUID) order.get("account_id");
            if (accountId != null) {
                orderCountLimitService.onOrderFirstFill(accountId, orderId);
            }
        }
        jdbc.update(
                """
                UPDATE orders
                SET executed_qty = ?, cum_quote = ?, status = ?, version = version + 1, updated_at = NOW()
                WHERE id = ?
                """,
                executed,
                cumQuote,
                to.name(),
                orderId);
        jdbc.update(
                """
                INSERT INTO order_events (order_id, event_type, from_status, to_status, payload)
                VALUES (?, 'FILL', ?, ?, ?)
                """,
                orderId,
                from.name(),
                to.name(),
                "tradeId=" + tradeId + ";qty=" + qty);

        if (to == OrderStatus.FILLED) {
            UUID reservationId = (UUID) order.get("reservation_id");
            if (reservationId != null) {
                // Price improvement / unused fee buffer returns to available.
                ledgerService.release(reservationId, "order-fill-release:" + orderId);
            }
        }
        OrderView view = loadOrderView(orderId);
        if (view != null) {
            userDataPublisher.publishExecutionReport(view, "TRADE", qty, price);
            userDataPublisher.publishAccountPosition(view.accountId());
            if (to == OrderStatus.FILLED && view.orderListIdRaw() != null) {
                events.publishEvent(new OrderTerminalEvent(orderId, OrderStatus.FILLED.name(), view.orderListIdRaw()));
            }
        }
    }

    private OrderView loadOrderView(long orderId) {
        return jdbc.query(
                "SELECT * FROM orders WHERE id = ?",
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    Long listId = null;
                    Object rawList = rs.getObject("order_list_id");
                    if (rawList instanceof Number n) {
                        listId = n.longValue();
                    }
                    Long goodTillDate = null;
                    OffsetDateTime gtd = rs.getObject("good_till_date", OffsetDateTime.class);
                    if (gtd != null) {
                        goodTillDate = gtd.toInstant().toEpochMilli();
                    }
                    boolean usedSor = false;
                    String workingFloor = null;
                    try {
                        usedSor = rs.getBoolean("used_sor");
                        if (rs.wasNull()) {
                            usedSor = false;
                        }
                        workingFloor = rs.getString("working_floor");
                    } catch (java.sql.SQLException ignored) {
                        // pre-V30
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
                            rs.getBigDecimal("stop_price"),
                            null,
                            rs.getBigDecimal("iceberg_qty"),
                            goodTillDate,
                            rs.getBigDecimal("orig_qty"),
                            rs.getBigDecimal("executed_qty"),
                            BigDecimal.ZERO,
                            rs.getBigDecimal("cum_quote"),
                            rs.getString("status"),
                            (UUID) rs.getObject("reservation_id"),
                            rs.getString("mode"),
                            listId,
                            rs.getObject("created_at", OffsetDateTime.class),
                            rs.getObject("updated_at", OffsetDateTime.class),
                            usedSor,
                            workingFloor);
                },
                orderId);
    }

    private Map<String, Object> requireOrder(long orderId) {
        Map<String, Object> row = jdbc.query(
                """
                SELECT id, account_id, reservation_id, status, orig_qty, executed_qty, cum_quote
                FROM orders WHERE id = ? FOR UPDATE
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    return Map.of(
                            "id", rs.getLong("id"),
                            "account_id", rs.getObject("account_id"),
                            "reservation_id", rs.getObject("reservation_id"),
                            "status", rs.getString("status"),
                            "orig_qty", rs.getBigDecimal("orig_qty"),
                            "executed_qty", rs.getBigDecimal("executed_qty"),
                            "cum_quote", rs.getBigDecimal("cum_quote"));
                },
                orderId);
        if (row == null) {
            throw new BusinessException("ORDER_NOT_FOUND", "Order not found: " + orderId, HttpStatus.NOT_FOUND);
        }
        return row;
    }

    private Map<String, Object> requireSymbol(String symbol) {
        Map<String, Object> row = jdbc.query(
                "SELECT base_asset, quote_asset, price_scale, maker_fee_bps, taker_fee_bps FROM symbols WHERE symbol = ?",
                rs -> rs.next()
                        ? Map.of(
                                "base_asset", rs.getString("base_asset"),
                                "quote_asset", rs.getString("quote_asset"),
                                "price_scale", rs.getInt("price_scale"),
                                "maker_fee_bps", rs.getInt("maker_fee_bps"),
                                "taker_fee_bps", rs.getInt("taker_fee_bps"))
                        : null,
                symbol.toUpperCase());
        if (row == null) {
            throw new BusinessException("SYMBOL_NOT_FOUND", "Symbol not found", HttpStatus.BAD_REQUEST);
        }
        return row;
    }
}
