package com.exchange.core.clearing;

import com.exchange.core.common.api.BusinessException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class TradeQueryService {

    private final JdbcTemplate jdbc;

    public TradeQueryService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record MyTradesQuery(
            String symbol, Long orderId, Long startTime, Long endTime, Long fromId, int limit) {}

    public List<TradeView> listMyTrades(UUID accountId, MyTradesQuery query) {
        int capped = Math.min(Math.max(query.limit(), 1), 1000);
        if (query.orderId() != null && (query.symbol() == null || query.symbol().isBlank())) {
            throw new BusinessException(
                    "SYMBOL_REQUIRED", "symbol is required when orderId is set", HttpStatus.BAD_REQUEST);
        }
        if (query.startTime() != null && query.endTime() != null) {
            long span = query.endTime() - query.startTime();
            if (span < 0) {
                throw new BusinessException("INVALID_TIME", "endTime must be >= startTime", HttpStatus.BAD_REQUEST);
            }
            // Binance: start/end window max 24h. Keep the same guard.
            if (span > 24L * 60 * 60 * 1000) {
                throw new BusinessException(
                        "INVALID_TIME", "startTime/endTime window cannot exceed 24h", HttpStatus.BAD_REQUEST);
            }
        }

        StringBuilder sql = new StringBuilder(
                """
                SELECT id, trade_id, symbol, price, qty, maker_order_id, taker_order_id,
                       maker_account_id, taker_account_id, taker_side, sequence_id,
                       maker_fee, taker_fee, fee_asset, created_at
                FROM trades
                WHERE (maker_account_id = ? OR taker_account_id = ?)
                """);
        List<Object> args = new ArrayList<>();
        args.add(accountId);
        args.add(accountId);

        if (query.symbol() != null && !query.symbol().isBlank()) {
            sql.append(" AND symbol = ?");
            args.add(query.symbol().toUpperCase());
        }
        if (query.orderId() != null) {
            sql.append(" AND (maker_order_id = ? OR taker_order_id = ?)");
            args.add(query.orderId());
            args.add(query.orderId());
        }
        if (query.startTime() != null) {
            sql.append(" AND created_at >= ?");
            args.add(Timestamp.from(Instant.ofEpochMilli(query.startTime())));
        }
        if (query.endTime() != null) {
            sql.append(" AND created_at <= ?");
            args.add(Timestamp.from(Instant.ofEpochMilli(query.endTime())));
        }
        if (query.fromId() != null) {
            sql.append(" AND id >= ?");
            args.add(query.fromId());
        }

        if (query.fromId() != null) {
            sql.append(" ORDER BY id ASC");
        } else {
            sql.append(" ORDER BY id DESC");
        }
        sql.append(" LIMIT ?");
        args.add(capped);

        return jdbc.query(sql.toString(), (rs, i) -> mapTrade(rs, accountId), args.toArray());
    }

    public List<TradeView> listForOrder(UUID accountId, long orderId) {
        String symbol = jdbc.query(
                "SELECT symbol FROM orders WHERE id = ? AND account_id = ?",
                rs -> rs.next() ? rs.getString(1) : null,
                orderId,
                accountId);
        if (symbol == null) {
            throw new BusinessException("ORDER_NOT_FOUND", "Order not found", HttpStatus.NOT_FOUND);
        }
        return listMyTrades(accountId, new MyTradesQuery(symbol, orderId, null, null, null, 1000));
    }

    private TradeView mapTrade(ResultSet rs, UUID accountId) throws SQLException {
        UUID makerAccountId = (UUID) rs.getObject("maker_account_id");
        UUID takerAccountId = (UUID) rs.getObject("taker_account_id");
        String takerSide = rs.getString("taker_side");
        boolean isMaker = accountId.equals(makerAccountId);
        boolean isTaker = accountId.equals(takerAccountId);
        if (!isMaker && !isTaker) {
            throw new IllegalStateException("Trade not related to account");
        }

        boolean isBuyer;
        if (isTaker) {
            isBuyer = "BUY".equalsIgnoreCase(takerSide);
        } else {
            isBuyer = !"BUY".equalsIgnoreCase(takerSide);
        }

        BigDecimal price = rs.getBigDecimal("price");
        BigDecimal qty = rs.getBigDecimal("qty");
        BigDecimal quoteQty = price.multiply(qty).setScale(8, RoundingMode.HALF_UP);
        BigDecimal commission = isMaker ? rs.getBigDecimal("maker_fee") : rs.getBigDecimal("taker_fee");
        long orderId = isMaker ? rs.getLong("maker_order_id") : rs.getLong("taker_order_id");
        Instant created = rs.getObject("created_at", java.time.OffsetDateTime.class).toInstant();

        return new TradeView(
                rs.getString("symbol"),
                rs.getLong("id"),
                rs.getString("trade_id"),
                orderId,
                -1L,
                price,
                qty,
                quoteQty,
                commission,
                rs.getString("fee_asset"),
                created.toEpochMilli(),
                isBuyer,
                isMaker,
                true);
    }
}
