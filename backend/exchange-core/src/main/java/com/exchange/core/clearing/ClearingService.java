package com.exchange.core.clearing;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.service.LedgerService;
import com.exchange.core.matching.MatchingClient.TradeDto;
import com.exchange.core.order.domain.OrderStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClearingService {

    private final JdbcTemplate jdbc;
    private final LedgerService ledgerService;

    public ClearingService(JdbcTemplate jdbc, LedgerService ledgerService) {
        this.jdbc = jdbc;
        this.ledgerService = ledgerService;
    }

    @Transactional
    public void applyTrade(TradeDto trade) {
        Integer exists = jdbc.query(
                "SELECT 1 FROM trades WHERE trade_id = ?",
                rs -> rs.next() ? 1 : null,
                trade.tradeId());
        if (exists != null) {
            return;
        }

        Map<String, Object> maker = requireOrder(trade.makerOrderId());
        Map<String, Object> taker = requireOrder(trade.takerOrderId());
        Map<String, Object> symbol = requireSymbol(trade.symbol());

        String base = (String) symbol.get("base_asset");
        String quote = (String) symbol.get("quote_asset");
        int quoteScale = ((Number) symbol.get("price_scale")).intValue();
        int takerFeeBps = ((Number) symbol.get("taker_fee_bps")).intValue();
        int makerFeeBps = ((Number) symbol.get("maker_fee_bps")).intValue();

        BigDecimal quoteAmount = trade.price().multiply(trade.qty()).setScale(Math.max(quoteScale, 8), RoundingMode.HALF_UP);
        boolean takerIsBuy = "BUY".equalsIgnoreCase(trade.takerSide());

        Map<String, Object> buyOrder = takerIsBuy ? taker : maker;
        Map<String, Object> sellOrder = takerIsBuy ? maker : taker;
        int buyFeeBps = takerIsBuy ? takerFeeBps : makerFeeBps;
        int sellFeeBps = takerIsBuy ? makerFeeBps : takerFeeBps;
        BigDecimal buyFee = quoteAmount.multiply(BigDecimal.valueOf(buyFeeBps))
                .divide(BigDecimal.valueOf(10000), Math.max(quoteScale, 8), RoundingMode.HALF_UP);
        BigDecimal sellFee = quoteAmount.multiply(BigDecimal.valueOf(sellFeeBps))
                .divide(BigDecimal.valueOf(10000), Math.max(quoteScale, 8), RoundingMode.HALF_UP);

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

        applyFill(trade.makerOrderId(), trade.qty(), quoteAmount);
        applyFill(trade.takerOrderId(), trade.qty(), quoteAmount);

        jdbc.update(
                """
                INSERT INTO trades (
                  trade_id, symbol, price, qty, maker_order_id, taker_order_id,
                  maker_account_id, taker_account_id, taker_side, sequence_id
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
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
                trade.sequenceId());
    }

    private void applyFill(long orderId, BigDecimal qty, BigDecimal quoteAmount) {
        Map<String, Object> order = requireOrder(orderId);
        BigDecimal executed = ((BigDecimal) order.get("executed_qty")).add(qty);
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
                "qty=" + qty);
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
