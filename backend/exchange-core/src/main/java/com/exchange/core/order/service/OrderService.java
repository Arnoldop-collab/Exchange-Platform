package com.exchange.core.order.service;

import com.exchange.core.clearing.ClearingService;
import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.LedgerModels.ReservationResult;
import com.exchange.core.ledger.Money;
import com.exchange.core.ledger.service.LedgerService;
import com.exchange.core.matching.MatchingClient;
import com.exchange.core.matching.MatchingClient.MatchResultDto;
import com.exchange.core.matching.MatchingClient.TradeDto;
import com.exchange.core.order.domain.OrderStatus;
import com.exchange.core.order.domain.OrderView;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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

    public OrderService(
            JdbcTemplate jdbc,
            LedgerService ledgerService,
            MatchingClient matchingClient,
            ClearingService clearingService) {
        this.jdbc = jdbc;
        this.ledgerService = ledgerService;
        this.matchingClient = matchingClient;
        this.clearingService = clearingService;
    }

    public record PlaceOrderCommand(
            UUID userId,
            UUID accountId,
            String symbol,
            String side,
            String type,
            String tif,
            BigDecimal price,
            BigDecimal quantity,
            String clientOrderId) {}

    @Transactional
    public OrderView place(PlaceOrderCommand cmd) {
        String clientOrderId = cmd.clientOrderId().trim();
        OrderView existing = findByClientOrderId(cmd.accountId(), clientOrderId);
        if (existing != null) {
            return existing;
        }

        assertAccountOwner(cmd.userId(), cmd.accountId());
        Map<String, Object> symbol = loadTradingSymbol(cmd.symbol());
        String side = cmd.side().toUpperCase();
        String type = cmd.type().toUpperCase();
        String tif = cmd.tif() == null ? "GTC" : cmd.tif().toUpperCase();

        if (!"BUY".equals(side) && !"SELL".equals(side)) {
            throw new BusinessException("INVALID_SIDE", "side must be BUY or SELL", HttpStatus.BAD_REQUEST);
        }
        if (!"LIMIT".equals(type)) {
            throw new BusinessException("UNSUPPORTED_TYPE", "Currently only LIMIT is supported", HttpStatus.BAD_REQUEST);
        }
        if (!"GTC".equals(tif)) {
            throw new BusinessException("UNSUPPORTED_TIF", "Currently only GTC is supported", HttpStatus.BAD_REQUEST);
        }
        if (cmd.price() == null) {
            throw new BusinessException("PRICE_REQUIRED", "LIMIT order requires price", HttpStatus.BAD_REQUEST);
        }

        int priceScale = ((Number) symbol.get("price_scale")).intValue();
        int qtyScale = ((Number) symbol.get("qty_scale")).intValue();
        BigDecimal price = Money.normalize(cmd.price(), priceScale);
        BigDecimal qty = Money.normalize(cmd.quantity(), qtyScale);
        if (price.signum() <= 0 || qty.signum() <= 0) {
            throw new BusinessException("INVALID_AMOUNT", "price/qty must be positive", HttpStatus.BAD_REQUEST);
        }

        BigDecimal minQty = (BigDecimal) symbol.get("min_qty");
        BigDecimal minNotional = (BigDecimal) symbol.get("min_notional");
        if (qty.compareTo(minQty) < 0) {
            throw new BusinessException("MIN_QTY", "quantity below minQty", HttpStatus.BAD_REQUEST);
        }
        BigDecimal notional = price.multiply(qty).setScale(priceScale, RoundingMode.HALF_UP);
        if (notional.compareTo(minNotional) < 0) {
            throw new BusinessException("MIN_NOTIONAL", "notional below minNotional", HttpStatus.BAD_REQUEST);
        }

        String baseAsset = (String) symbol.get("base_asset");
        String quoteAsset = (String) symbol.get("quote_asset");
        String reserveAsset = "BUY".equals(side) ? quoteAsset : baseAsset;
        BigDecimal reserveAmount;
        if ("BUY".equals(side)) {
            int takerFeeBps = ((Number) symbol.get("taker_fee_bps")).intValue();
            BigDecimal feeBuffer = notional
                    .multiply(BigDecimal.valueOf(takerFeeBps))
                    .divide(BigDecimal.valueOf(10000), priceScale, RoundingMode.HALF_UP);
            reserveAmount = notional.add(feeBuffer);
        } else {
            reserveAmount = qty;
        }

        String reserveKey = "order-reserve:" + cmd.accountId() + ":" + clientOrderId;
        ReservationResult reservation = ledgerService.reserve(
                cmd.accountId(),
                reserveAsset,
                reserveAmount,
                "ORDER",
                clientOrderId,
                reserveKey);

        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var ps = connection.prepareStatement(
                    """
                    INSERT INTO orders (
                      client_order_id, user_id, account_id, symbol, side, ord_type, tif,
                      price, orig_qty, executed_qty, cum_quote, status, reservation_id, mode
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, ?, ?, 'LOCAL')
                    """,
                    new String[] {"id"});
            ps.setString(1, clientOrderId);
            ps.setObject(2, cmd.userId());
            ps.setObject(3, cmd.accountId());
            ps.setString(4, cmd.symbol().toUpperCase());
            ps.setString(5, side);
            ps.setString(6, type);
            ps.setString(7, tif);
            ps.setBigDecimal(8, price);
            ps.setBigDecimal(9, qty);
            ps.setString(10, OrderStatus.NEW.name());
            ps.setObject(11, reservation.reservationId());
            return ps;
        }, keyHolder);

        long orderId = keyHolder.getKey().longValue();
        appendEvent(orderId, "CREATED", null, OrderStatus.NEW, "reservation=" + reservation.reservationId());

        MatchResultDto match = matchingClient.place(new MatchingClient.PlaceRequest(
                cmd.symbol().toUpperCase(), orderId, cmd.accountId(), side, price, qty));
        if (match.trades() != null) {
            for (TradeDto trade : match.trades()) {
                clearingService.applyTrade(trade);
            }
        }
        if (Boolean.TRUE.equals(match.expired())) {
            expireRemaining(orderId, reservation.reservationId());
        }
        return requireOrder(orderId);
    }

    private void expireRemaining(long orderId, UUID reservationId) {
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
            ledgerService.release(reservationId, "order-stp-expire:" + orderId);
        }
        transition(orderId, current, OrderStatus.EXPIRED, "STP EXPIRE_TAKER");
    }

    @Transactional
    public OrderView cancel(UUID userId, UUID accountId, long orderId) {
        assertAccountOwner(userId, accountId);
        Map<String, Object> row = jdbc.query(
                """
                SELECT id, status, reservation_id, account_id, symbol
                FROM orders WHERE id = ? FOR UPDATE
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    return Map.of(
                            "id", rs.getLong("id"),
                            "status", rs.getString("status"),
                            "reservation_id", rs.getObject("reservation_id"),
                            "account_id", rs.getObject("account_id"),
                            "symbol", rs.getString("symbol"));
                },
                orderId);
        if (row == null) {
            throw new BusinessException("ORDER_NOT_FOUND", "Order not found", HttpStatus.NOT_FOUND);
        }
        if (!accountId.equals(row.get("account_id"))) {
            throw new BusinessException("ORDER_FORBIDDEN", "Order does not belong to account", HttpStatus.FORBIDDEN);
        }

        OrderStatus current = OrderStatus.valueOf((String) row.get("status"));
        if (current == OrderStatus.CANCELED) {
            return requireOrder(orderId);
        }
        if (!current.canTransitionTo(OrderStatus.CANCELED)) {
            throw new BusinessException("ORDER_FINISHED", "Order cannot be canceled from status " + current, HttpStatus.CONFLICT);
        }

        matchingClient.cancel(new MatchingClient.CancelRequest((String) row.get("symbol"), orderId));

        UUID reservationId = (UUID) row.get("reservation_id");
        if (reservationId != null) {
            ledgerService.release(reservationId, "order-release:" + orderId);
        }

        transition(orderId, current, OrderStatus.CANCELED, "canceled by user");
        return requireOrder(orderId);
    }

    public List<OrderView> listOpen(UUID accountId) {
        return jdbc.query(
                """
                SELECT * FROM orders
                WHERE account_id = ? AND status IN ('NEW', 'PARTIALLY_FILLED')
                ORDER BY id DESC
                """,
                this::mapOrder,
                accountId);
    }

    public List<OrderView> listHistory(UUID accountId, int limit) {
        int safeLimit = Math.min(Math.max(limit, 1), 200);
        return jdbc.query(
                """
                SELECT * FROM orders
                WHERE account_id = ?
                ORDER BY id DESC
                LIMIT ?
                """,
                this::mapOrder,
                accountId,
                safeLimit);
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

    private Map<String, Object> loadTradingSymbol(String symbol) {
        Map<String, Object> row = jdbc.query(
                "SELECT * FROM symbols WHERE symbol = ?",
                rs -> rs.next()
                        ? Map.of(
                                "symbol", rs.getString("symbol"),
                                "base_asset", rs.getString("base_asset"),
                                "quote_asset", rs.getString("quote_asset"),
                                "price_scale", rs.getInt("price_scale"),
                                "qty_scale", rs.getInt("qty_scale"),
                                "min_qty", rs.getBigDecimal("min_qty"),
                                "min_notional", rs.getBigDecimal("min_notional"),
                                "status", rs.getString("status"),
                                "taker_fee_bps", rs.getInt("taker_fee_bps"),
                                "maker_fee_bps", rs.getInt("maker_fee_bps"))
                        : null,
                symbol.toUpperCase());
        if (row == null) {
            throw new BusinessException("SYMBOL_NOT_FOUND", "Symbol not found", HttpStatus.BAD_REQUEST);
        }
        if (!"TRADING".equals(row.get("status"))) {
            throw new BusinessException("SYMBOL_HALTED", "Symbol not trading", HttpStatus.BAD_REQUEST);
        }
        return row;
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

    private OrderView mapOrder(ResultSet rs, int rowNum) throws SQLException {
        return new OrderView(
                rs.getLong("id"),
                rs.getString("client_order_id"),
                (UUID) rs.getObject("account_id"),
                rs.getString("symbol"),
                rs.getString("side"),
                rs.getString("ord_type"),
                rs.getString("tif"),
                rs.getBigDecimal("price"),
                rs.getBigDecimal("orig_qty"),
                rs.getBigDecimal("executed_qty"),
                rs.getBigDecimal("cum_quote"),
                rs.getString("status"),
                (UUID) rs.getObject("reservation_id"),
                rs.getString("mode"),
                rs.getObject("created_at", OffsetDateTime.class),
                rs.getObject("updated_at", OffsetDateTime.class));
    }
}
