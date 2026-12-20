package com.exchange.core.wallet;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.LedgerModels.LedgerTxResult;
import com.exchange.core.ledger.Money;
import com.exchange.core.ledger.service.LedgerService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Binance Spot Convert (LOCAL): getQuote / acceptQuote / orderStatus / exchangeInfo / tradeFlow /
 * limit placeOrder / cancelOrder / queryOpenOrders.
 * Ratios use simulated BTC-pivot rates — not live market prices.
 */
@Service
public class ConvertService {

    static final BigDecimal BNB_BTC = new BigDecimal("0.002");
    private static final long DEFAULT_VALID_MS = 10_000L;
    private static final long TRADE_FLOW_MAX_WINDOW_MS = 30L * 24 * 60 * 60 * 1000;
    private static final long DAY_MS = 24L * 60 * 60 * 1000;

    private final JdbcTemplate jdbc;
    private final LedgerService ledgerService;

    public ConvertService(JdbcTemplate jdbc, LedgerService ledgerService) {
        this.jdbc = jdbc;
        this.ledgerService = ledgerService;
    }

    /** Binance Spot {@code POST /sapi/v1/convert/getQuote}. */
    @Transactional
    public Map<String, Object> getQuote(
            UUID userId,
            UUID accountId,
            String fromAsset,
            String toAsset,
            BigDecimal fromAmount,
            BigDecimal toAmount,
            String validTime,
            String walletType) {
        if (fromAsset == null || fromAsset.isBlank() || toAsset == null || toAsset.isBlank()) {
            throw new BusinessException("ASSET_REQUIRED", "fromAsset and toAsset are required", HttpStatus.BAD_REQUEST);
        }
        String from = fromAsset.trim().toUpperCase();
        String to = toAsset.trim().toUpperCase();
        if (from.equals(to)) {
            throw new BusinessException("INVALID_CONVERT", "fromAsset and toAsset must differ", HttpStatus.BAD_REQUEST);
        }
        String wallet = (walletType == null || walletType.isBlank()) ? "SPOT" : walletType.trim().toUpperCase();
        if (!"SPOT".equals(wallet)) {
            throw new BusinessException(
                    "WALLET_UNSUPPORTED",
                    "Only SPOT walletType is supported in LOCAL",
                    HttpStatus.BAD_REQUEST);
        }
        if ((fromAmount == null || fromAmount.signum() <= 0)
                && (toAmount == null || toAmount.signum() <= 0)) {
            throw new BusinessException(
                    "AMOUNT_REQUIRED", "fromAmount or toAmount is required", HttpStatus.BAD_REQUEST);
        }
        if (fromAmount != null && fromAmount.signum() > 0 && toAmount != null && toAmount.signum() > 0) {
            throw new BusinessException(
                    "AMOUNT_CONFLICT", "Specify only one of fromAmount or toAmount", HttpStatus.BAD_REQUEST);
        }

        BigDecimal fromBtc = btcRate(from);
        BigDecimal toBtc = btcRate(to);
        // ratio = toAsset per 1 fromAsset
        BigDecimal ratio = fromBtc.divide(toBtc, 18, RoundingMode.HALF_UP);
        BigDecimal inverse = toBtc.divide(fromBtc, 18, RoundingMode.HALF_UP);

        int fromScale = scaleOf(from);
        int toScale = scaleOf(to);
        BigDecimal fromQty;
        BigDecimal toQty;
        if (fromAmount != null && fromAmount.signum() > 0) {
            fromQty = Money.normalize(fromAmount, fromScale);
            toQty = fromQty.multiply(ratio).setScale(toScale, RoundingMode.HALF_UP);
        } else {
            toQty = Money.normalize(toAmount, toScale);
            fromQty = toQty.multiply(inverse).setScale(fromScale, RoundingMode.HALF_UP);
        }
        if (fromQty.signum() <= 0 || toQty.signum() <= 0) {
            throw new BusinessException("INVALID_AMOUNT", "Converted amounts must be positive", HttpStatus.BAD_REQUEST);
        }
        assertWithinLimits(from, fromQty, to, toQty);

        long validMs = parseValidTimeMs(validTime);
        long now = System.currentTimeMillis();
        String quoteId = String.valueOf(Math.abs(ThreadLocalRandom.current().nextLong(1_000_000_000L, 9_999_999_999L)));

        jdbc.update(
                """
                INSERT INTO convert_quotes (
                    quote_id, account_id, user_id, from_asset, to_asset,
                    from_amount, to_amount, ratio, inverse_ratio, wallet_type,
                    valid_until_ms, status, created_at_ms)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'OPEN', ?)
                """,
                quoteId,
                accountId,
                userId,
                from,
                to,
                fromQty,
                toQty,
                ratio,
                inverse,
                wallet,
                now + validMs,
                now);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("quoteId", quoteId);
        out.put("ratio", plain(ratio));
        out.put("inverseRatio", plain(inverse));
        out.put("validTimestamp", now + validMs);
        out.put("toAmount", plain(toQty));
        out.put("fromAmount", plain(fromQty));
        return out;
    }

    /** Binance Spot {@code POST /sapi/v1/convert/acceptQuote}. */
    @Transactional
    public Map<String, Object> acceptQuote(UUID userId, UUID accountId, String quoteId) {
        if (quoteId == null || quoteId.isBlank()) {
            throw new BusinessException("QUOTE_REQUIRED", "quoteId is required", HttpStatus.BAD_REQUEST);
        }
        Map<String, Object> quote = jdbc.query(
                """
                SELECT quote_id, account_id, from_asset, to_asset, from_amount, to_amount,
                       ratio, inverse_ratio, valid_until_ms, status
                FROM convert_quotes
                WHERE quote_id = ?
                FOR UPDATE
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("quoteId", rs.getString("quote_id"));
                    m.put("accountId", (UUID) rs.getObject("account_id"));
                    m.put("fromAsset", rs.getString("from_asset"));
                    m.put("toAsset", rs.getString("to_asset"));
                    m.put("fromAmount", rs.getBigDecimal("from_amount"));
                    m.put("toAmount", rs.getBigDecimal("to_amount"));
                    m.put("ratio", rs.getBigDecimal("ratio"));
                    m.put("inverseRatio", rs.getBigDecimal("inverse_ratio"));
                    m.put("validUntil", rs.getLong("valid_until_ms"));
                    m.put("status", rs.getString("status"));
                    return m;
                },
                quoteId.trim());
        if (quote == null) {
            throw new BusinessException("QUOTE_NOT_FOUND", "Unknown quoteId", HttpStatus.BAD_REQUEST);
        }
        if (!accountId.equals(quote.get("accountId"))) {
            throw new BusinessException("QUOTE_FORBIDDEN", "Quote does not belong to account", HttpStatus.FORBIDDEN);
        }

        // Idempotent accept
        Long existingOrder = jdbc.query(
                "SELECT order_id FROM convert_orders WHERE quote_id = ?",
                rs -> rs.next() ? rs.getLong(1) : null,
                quoteId.trim());
        if (existingOrder != null) {
            return orderStatus(accountId, existingOrder);
        }

        long now = System.currentTimeMillis();
        if ("EXPIRED".equals(quote.get("status")) || now > (Long) quote.get("validUntil")) {
            jdbc.update("UPDATE convert_quotes SET status = 'EXPIRED' WHERE quote_id = ?", quoteId.trim());
            throw new BusinessException("QUOTE_EXPIRED", "Quote has expired", HttpStatus.BAD_REQUEST);
        }
        if (!"OPEN".equals(quote.get("status"))) {
            throw new BusinessException("QUOTE_NOT_OPEN", "Quote is not open", HttpStatus.BAD_REQUEST);
        }

        String idem = "convert:" + quoteId.trim();
        LedgerTxResult tx = ledgerService.convertSpot(
                accountId,
                (String) quote.get("fromAsset"),
                (BigDecimal) quote.get("fromAmount"),
                (String) quote.get("toAsset"),
                (BigDecimal) quote.get("toAmount"),
                idem);

        Long orderId = jdbc.query(
                """
                INSERT INTO convert_orders (
                    quote_id, account_id, user_id, from_asset, to_asset,
                    from_amount, to_amount, ratio, inverse_ratio, order_status,
                    ledger_tx_id, create_time_ms)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'SUCCESS', ?, ?)
                RETURNING order_id
                """,
                rs -> rs.next() ? rs.getLong(1) : null,
                quoteId.trim(),
                accountId,
                userId,
                quote.get("fromAsset"),
                quote.get("toAsset"),
                quote.get("fromAmount"),
                quote.get("toAmount"),
                quote.get("ratio"),
                quote.get("inverseRatio"),
                tx.txId(),
                now);
        jdbc.update("UPDATE convert_quotes SET status = 'ACCEPTED' WHERE quote_id = ?", quoteId.trim());
        if (orderId == null) {
            throw new IllegalStateException("Failed to persist convert order");
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("orderId", String.valueOf(orderId));
        out.put("createTime", now);
        out.put("orderStatus", "SUCCESS");
        return out;
    }

    /** Binance Spot {@code GET /sapi/v1/convert/orderStatus}. */
    public Map<String, Object> orderStatus(UUID accountId, Long orderId) {
        if (orderId == null) {
            throw new BusinessException("ORDER_REQUIRED", "orderId is required", HttpStatus.BAD_REQUEST);
        }
        Map<String, Object> row = jdbc.query(
                """
                SELECT order_id, order_status, from_asset, to_asset, from_amount, to_amount,
                       ratio, inverse_ratio, create_time_ms
                FROM convert_orders
                WHERE order_id = ? AND account_id = ?
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("orderId", String.valueOf(rs.getLong("order_id")));
                    m.put("orderStatus", rs.getString("order_status"));
                    m.put("fromAsset", rs.getString("from_asset"));
                    m.put("fromAmount", plain(rs.getBigDecimal("from_amount")));
                    m.put("toAsset", rs.getString("to_asset"));
                    m.put("toAmount", plain(rs.getBigDecimal("to_amount")));
                    m.put("ratio", plain(rs.getBigDecimal("ratio")));
                    m.put("inverseRatio", plain(rs.getBigDecimal("inverse_ratio")));
                    m.put("createTime", rs.getLong("create_time_ms"));
                    return m;
                },
                orderId,
                accountId);
        if (row == null) {
            throw new BusinessException("ORDER_NOT_FOUND", "Unknown convert order", HttpStatus.BAD_REQUEST);
        }
        return row;
    }

    /** Binance Spot {@code GET /sapi/v1/convert/exchangeInfo}. */
    public List<Map<String, Object>> exchangeInfo(String fromAsset, String toAsset) {
        String fromFilter =
                fromAsset == null || fromAsset.isBlank() ? null : fromAsset.trim().toUpperCase();
        String toFilter = toAsset == null || toAsset.isBlank() ? null : toAsset.trim().toUpperCase();
        List<String> assets = convertibleAssets();
        if (fromFilter != null && !assets.contains(fromFilter)) {
            throw new BusinessException("ASSET_INVALID", "Unknown fromAsset: " + fromFilter, HttpStatus.BAD_REQUEST);
        }
        if (toFilter != null && !assets.contains(toFilter)) {
            throw new BusinessException("ASSET_INVALID", "Unknown toAsset: " + toFilter, HttpStatus.BAD_REQUEST);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (String from : assets) {
            if (fromFilter != null && !fromFilter.equals(from)) {
                continue;
            }
            for (String to : assets) {
                if (from.equals(to)) {
                    continue;
                }
                if (toFilter != null && !toFilter.equals(to)) {
                    continue;
                }
                out.add(pairLimits(from, to));
            }
        }
        return out;
    }

    /** Binance Spot {@code GET /sapi/v1/convert/assetInfo}. */
    public List<Map<String, Object>> assetInfo() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (String asset : convertibleAssets()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("asset", asset);
            row.put("fraction", scaleOf(asset));
            out.add(row);
        }
        return out;
    }

    /**
     * Binance Spot {@code GET /sapi/v1/convert/tradeFlow}.
     * {@code startTime}/{@code endTime} required; window ≤ 30 days.
     *
     * <p>Merges market {@code convert_orders} with SUCCESS {@code convert_limit_orders}
     * (limit fills use synthetic quoteId {@code LIMIT:} + orderId).
     */
    public Map<String, Object> tradeFlow(UUID accountId, Long startTime, Long endTime, Integer limit) {
        if (startTime == null || endTime == null) {
            throw new BusinessException(
                    "TIME_REQUIRED", "startTime and endTime are required", HttpStatus.BAD_REQUEST);
        }
        if (startTime > endTime) {
            throw new BusinessException("INVALID_TIME", "startTime must be <= endTime", HttpStatus.BAD_REQUEST);
        }
        if (endTime - startTime > TRADE_FLOW_MAX_WINDOW_MS) {
            throw new BusinessException(
                    "INVALID_TIME", "Query window must be within 30 days", HttpStatus.BAD_REQUEST);
        }
        int lim = limit == null ? 100 : Math.min(1000, Math.max(1, limit));

        List<Map<String, Object>> list = jdbc.query(
                """
                SELECT quote_id, order_id, order_status, from_asset, from_amount,
                       to_asset, to_amount, ratio, inverse_ratio, create_time_ms
                FROM (
                    SELECT quote_id, order_id, order_status, from_asset, from_amount,
                           to_asset, to_amount, ratio, inverse_ratio, create_time_ms
                    FROM convert_orders
                    WHERE account_id = ?
                      AND create_time_ms >= ? AND create_time_ms <= ?
                    UNION ALL
                    SELECT ('LIMIT:' || order_id::text) AS quote_id,
                           order_id,
                           status AS order_status,
                           from_asset, from_amount, to_asset, to_amount,
                           ratio, inverse_ratio, create_time_ms
                    FROM convert_limit_orders
                    WHERE account_id = ?
                      AND status = 'SUCCESS'
                      AND create_time_ms >= ? AND create_time_ms <= ?
                ) t
                ORDER BY create_time_ms DESC, order_id DESC
                LIMIT ?
                """,
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("quoteId", rs.getString("quote_id"));
                    m.put("orderId", rs.getLong("order_id"));
                    m.put("orderStatus", rs.getString("order_status"));
                    m.put("fromAsset", rs.getString("from_asset"));
                    m.put("fromAmount", plain(rs.getBigDecimal("from_amount")));
                    m.put("toAsset", rs.getString("to_asset"));
                    m.put("toAmount", plain(rs.getBigDecimal("to_amount")));
                    m.put("ratio", plain(rs.getBigDecimal("ratio")));
                    m.put("inverseRatio", plain(rs.getBigDecimal("inverse_ratio")));
                    m.put("createTime", rs.getLong("create_time_ms"));
                    return m;
                },
                accountId,
                startTime,
                endTime,
                accountId,
                startTime,
                endTime,
                lim + 1);

        boolean more = list.size() > lim;
        if (more) {
            list = list.subList(0, lim);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("list", list);
        out.put("startTime", startTime);
        out.put("endTime", endTime);
        out.put("limit", lim);
        out.put("moreData", more);
        return out;
    }

    /**
     * Binance Spot {@code POST /sapi/v1/convert/limit/placeOrder}.
     * Reserves {@code fromAsset}; status {@code PROCESS} until filled/canceled/expired.
     */
    @Transactional
    public Map<String, Object> placeLimitOrder(
            UUID userId,
            UUID accountId,
            String baseAsset,
            String quoteAsset,
            BigDecimal limitPrice,
            String side,
            String expiredType,
            BigDecimal baseAmount,
            BigDecimal quoteAmount,
            String walletType) {
        if (baseAsset == null || baseAsset.isBlank() || quoteAsset == null || quoteAsset.isBlank()) {
            throw new BusinessException(
                    "ASSET_REQUIRED", "baseAsset and quoteAsset are required", HttpStatus.BAD_REQUEST);
        }
        if (limitPrice == null || limitPrice.signum() <= 0) {
            throw new BusinessException("LIMIT_REQUIRED", "limitPrice must be positive", HttpStatus.BAD_REQUEST);
        }
        if (side == null || side.isBlank()) {
            throw new BusinessException("SIDE_REQUIRED", "side is required", HttpStatus.BAD_REQUEST);
        }
        String base = baseAsset.trim().toUpperCase();
        String quote = quoteAsset.trim().toUpperCase();
        String sd = side.trim().toUpperCase();
        if (!"BUY".equals(sd) && !"SELL".equals(sd)) {
            throw new BusinessException("INVALID_SIDE", "side must be BUY or SELL", HttpStatus.BAD_REQUEST);
        }
        String wallet = (walletType == null || walletType.isBlank()) ? "SPOT" : walletType.trim().toUpperCase();
        if (!"SPOT".equals(wallet)) {
            throw new BusinessException(
                    "WALLET_UNSUPPORTED", "Only SPOT walletType is supported in LOCAL", HttpStatus.BAD_REQUEST);
        }
        long expireMs = parseExpiredTypeMs(expiredType);
        if (base.equals(quote)) {
            throw new BusinessException("INVALID_CONVERT", "baseAsset and quoteAsset must differ", HttpStatus.BAD_REQUEST);
        }

        boolean hasBase = baseAmount != null && baseAmount.signum() > 0;
        boolean hasQuote = quoteAmount != null && quoteAmount.signum() > 0;
        if (hasBase == hasQuote) {
            throw new BusinessException(
                    "AMOUNT_REQUIRED",
                    "Specify exactly one of baseAmount or quoteAmount",
                    HttpStatus.BAD_REQUEST);
        }

        int baseScale = scaleOf(base);
        int quoteScale = scaleOf(quote);
        BigDecimal price = Money.normalize(limitPrice, Math.max(baseScale, quoteScale) + 8);
        BigDecimal baseQty;
        BigDecimal quoteQty;
        if (hasBase) {
            baseQty = Money.normalize(baseAmount, baseScale);
            quoteQty = baseQty.multiply(price).setScale(quoteScale, RoundingMode.HALF_UP);
        } else {
            quoteQty = Money.normalize(quoteAmount, quoteScale);
            baseQty = quoteQty.divide(price, baseScale, RoundingMode.HALF_UP);
        }
        if (baseQty.signum() <= 0 || quoteQty.signum() <= 0) {
            throw new BusinessException("INVALID_AMOUNT", "Converted amounts must be positive", HttpStatus.BAD_REQUEST);
        }

        String from;
        String to;
        BigDecimal fromQty;
        BigDecimal toQty;
        if ("BUY".equals(sd)) {
            // Pay quote to receive base
            from = quote;
            to = base;
            fromQty = quoteQty;
            toQty = baseQty;
        } else {
            from = base;
            to = quote;
            fromQty = baseQty;
            toQty = quoteQty;
        }
        assertWithinLimits(from, fromQty, to, toQty);

        BigDecimal ratio = toQty.divide(fromQty, 18, RoundingMode.HALF_UP);
        BigDecimal inverse = fromQty.divide(toQty, 18, RoundingMode.HALF_UP);
        long now = System.currentTimeMillis();
        long expiredAt = now + expireMs;

        String bizId = "cvtlim:" + accountId + ":" + now;
        var reservation = ledgerService.reserve(
                accountId, from, fromQty, "CONVERT_LIMIT", bizId, "cvtlim-rsv:" + bizId);

        Long orderId = jdbc.query(
                """
                INSERT INTO convert_limit_orders (
                    account_id, user_id, base_asset, quote_asset, side, limit_price,
                    from_asset, to_asset, from_amount, to_amount, ratio, inverse_ratio,
                    expired_type, expired_timestamp_ms, status, reservation_id, create_time_ms)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PROCESS', ?, ?)
                RETURNING order_id
                """,
                rs -> rs.next() ? rs.getLong(1) : null,
                accountId,
                userId,
                base,
                quote,
                sd,
                price,
                from,
                to,
                fromQty,
                toQty,
                ratio,
                inverse,
                normalizeExpiredType(expiredType),
                expiredAt,
                reservation.reservationId(),
                now);
        if (orderId == null) {
            throw new IllegalStateException("Failed to persist convert limit order");
        }

        // Auto-fill when simulated market already crosses the limit.
        if (limitSatisfied(base, quote, sd, price)) {
            return fillLimitOrder(accountId, orderId, true);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("orderId", orderId);
        out.put("status", "PROCESS");
        return out;
    }

    /** Binance Spot {@code POST /sapi/v1/convert/limit/cancelOrder}. */
    @Transactional
    public Map<String, Object> cancelLimitOrder(UUID accountId, Long orderId) {
        if (orderId == null) {
            throw new BusinessException("ORDER_REQUIRED", "orderId is required", HttpStatus.BAD_REQUEST);
        }
        Map<String, Object> row = lockLimitOrder(accountId, orderId);
        String status = (String) row.get("status");
        if ("CANCELED".equals(status)) {
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("orderId", orderId);
            out.put("status", "CANCELED");
            return out;
        }
        if (!"PROCESS".equals(status)) {
            throw new BusinessException(
                    "ORDER_NOT_CANCELABLE",
                    "Only PROCESS convert limit orders can be canceled",
                    HttpStatus.BAD_REQUEST);
        }
        UUID reservationId = (UUID) row.get("reservationId");
        if (reservationId != null) {
            ledgerService.release(reservationId, "cvtlim-rel:" + orderId);
        }
        jdbc.update(
                "UPDATE convert_limit_orders SET status = 'CANCELED' WHERE order_id = ? AND status = 'PROCESS'",
                orderId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("orderId", orderId);
        out.put("status", "CANCELED");
        return out;
    }

    /** Binance Spot {@code GET /sapi/v1/convert/limit/queryOpenOrders}. */
    @Transactional
    public Map<String, Object> queryOpenLimitOrders(UUID accountId) {
        expireOpenLimitOrders(accountId);
        List<Map<String, Object>> list = jdbc.query(
                """
                SELECT order_id, from_asset, from_amount, to_asset, to_amount,
                       ratio, inverse_ratio, create_time_ms, expired_timestamp_ms, status
                FROM convert_limit_orders
                WHERE account_id = ? AND status = 'PROCESS'
                ORDER BY create_time_ms DESC, order_id DESC
                """,
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("quoteId", "");
                    m.put("orderId", rs.getLong("order_id"));
                    m.put("orderStatus", rs.getString("status"));
                    m.put("fromAsset", rs.getString("from_asset"));
                    m.put("fromAmount", plain(rs.getBigDecimal("from_amount")));
                    m.put("toAsset", rs.getString("to_asset"));
                    m.put("toAmount", plain(rs.getBigDecimal("to_amount")));
                    m.put("ratio", plain(rs.getBigDecimal("ratio")));
                    m.put("inverseRatio", plain(rs.getBigDecimal("inverse_ratio")));
                    m.put("createTime", rs.getLong("create_time_ms"));
                    m.put("expiredTimestamp", rs.getLong("expired_timestamp_ms"));
                    return m;
                },
                accountId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("list", list);
        return out;
    }

    /**
     * LOCAL ops: fill a PROCESS limit order when simulated market crosses limitPrice
     * (or {@code force} for smoke).
     */
    @Transactional
    public Map<String, Object> fillLimitOrder(UUID accountId, Long orderId, boolean force) {
        Map<String, Object> row = lockLimitOrder(accountId, orderId);
        String status = (String) row.get("status");
        if ("SUCCESS".equals(status)) {
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("orderId", orderId);
            out.put("status", "SUCCESS");
            out.put("reused", true);
            return out;
        }
        if (!"PROCESS".equals(status)) {
            throw new BusinessException(
                    "ORDER_NOT_FILLABLE",
                    "Only PROCESS convert limit orders can be filled",
                    HttpStatus.BAD_REQUEST);
        }
        long now = System.currentTimeMillis();
        if (now > (Long) row.get("expiredTimestamp")) {
            UUID reservationId = (UUID) row.get("reservationId");
            if (reservationId != null) {
                ledgerService.release(reservationId, "cvtlim-exp:" + orderId);
            }
            jdbc.update(
                    "UPDATE convert_limit_orders SET status = 'EXPIRED' WHERE order_id = ? AND status = 'PROCESS'",
                    orderId);
            throw new BusinessException("ORDER_EXPIRED", "Convert limit order expired", HttpStatus.BAD_REQUEST);
        }
        String base = (String) row.get("baseAsset");
        String quote = (String) row.get("quoteAsset");
        String side = (String) row.get("side");
        BigDecimal price = (BigDecimal) row.get("limitPrice");
        if (!force && !limitSatisfied(base, quote, side, price)) {
            throw new BusinessException(
                    "LIMIT_NOT_REACHED",
                    "Simulated market has not crossed limitPrice",
                    HttpStatus.BAD_REQUEST);
        }

        UUID reservationId = (UUID) row.get("reservationId");
        if (reservationId != null) {
            ledgerService.release(reservationId, "cvtlim-fill-rel:" + orderId);
        }
        String from = (String) row.get("fromAsset");
        String to = (String) row.get("toAsset");
        BigDecimal fromAmt = (BigDecimal) row.get("fromAmount");
        BigDecimal toAmt = (BigDecimal) row.get("toAmount");
        LedgerTxResult tx = ledgerService.convertSpot(
                accountId, from, fromAmt, to, toAmt, "cvtlim-fill:" + orderId);
        jdbc.update(
                """
                UPDATE convert_limit_orders
                SET status = 'SUCCESS', ledger_tx_id = ?, reservation_id = NULL
                WHERE order_id = ? AND status = 'PROCESS'
                """,
                tx.txId(),
                orderId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("orderId", orderId);
        out.put("status", "SUCCESS");
        out.put("ledgerTxId", tx.txId().toString());
        return out;
    }

    static long parseExpiredTypeMs(String expiredType) {
        String t = normalizeExpiredType(expiredType);
        return switch (t) {
            case "1_D" -> 1 * DAY_MS;
            case "3_D" -> 3 * DAY_MS;
            case "7_D" -> 7 * DAY_MS;
            case "30_D" -> 30 * DAY_MS;
            default -> throw new BusinessException(
                    "INVALID_EXPIRED_TYPE", "expiredType must be 1_D|3_D|7_D|30_D", HttpStatus.BAD_REQUEST);
        };
    }

    static String normalizeExpiredType(String expiredType) {
        if (expiredType == null || expiredType.isBlank()) {
            return "1_D";
        }
        String t = expiredType.trim().toUpperCase();
        if ("1_D".equals(t) || "3_D".equals(t) || "7_D".equals(t) || "30_D".equals(t)) {
            return t;
        }
        throw new BusinessException(
                "INVALID_EXPIRED_TYPE", "expiredType must be 1_D|3_D|7_D|30_D", HttpStatus.BAD_REQUEST);
    }

    /** Quote-per-base market from simulated BTC pivot. */
    boolean limitSatisfied(String base, String quote, String side, BigDecimal limitPrice) {
        BigDecimal market = marketQuotePerBase(base, quote);
        if ("BUY".equals(side)) {
            return market.compareTo(limitPrice) <= 0;
        }
        return market.compareTo(limitPrice) >= 0;
    }

    BigDecimal marketQuotePerBase(String base, String quote) {
        BigDecimal baseBtc = btcRate(base);
        BigDecimal quoteBtc = btcRate(quote);
        return baseBtc.divide(quoteBtc, 18, RoundingMode.HALF_UP);
    }

    private void expireOpenLimitOrders(UUID accountId) {
        long now = System.currentTimeMillis();
        List<Map<String, Object>> expired = jdbc.query(
                """
                SELECT order_id, reservation_id
                FROM convert_limit_orders
                WHERE account_id = ? AND status = 'PROCESS' AND expired_timestamp_ms < ?
                FOR UPDATE
                """,
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("orderId", rs.getLong("order_id"));
                    m.put("reservationId", (UUID) rs.getObject("reservation_id"));
                    return m;
                },
                accountId,
                now);
        for (Map<String, Object> row : expired) {
            Long oid = (Long) row.get("orderId");
            UUID rid = (UUID) row.get("reservationId");
            if (rid != null) {
                ledgerService.release(rid, "cvtlim-exp:" + oid);
            }
            jdbc.update(
                    "UPDATE convert_limit_orders SET status = 'EXPIRED', reservation_id = NULL WHERE order_id = ?",
                    oid);
        }
    }

    private Map<String, Object> lockLimitOrder(UUID accountId, Long orderId) {
        Map<String, Object> row = jdbc.query(
                """
                SELECT order_id, account_id, base_asset, quote_asset, side, limit_price,
                       from_asset, to_asset, from_amount, to_amount, status,
                       reservation_id, expired_timestamp_ms
                FROM convert_limit_orders
                WHERE order_id = ? AND account_id = ?
                FOR UPDATE
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("orderId", rs.getLong("order_id"));
                    m.put("accountId", (UUID) rs.getObject("account_id"));
                    m.put("baseAsset", rs.getString("base_asset"));
                    m.put("quoteAsset", rs.getString("quote_asset"));
                    m.put("side", rs.getString("side"));
                    m.put("limitPrice", rs.getBigDecimal("limit_price"));
                    m.put("fromAsset", rs.getString("from_asset"));
                    m.put("toAsset", rs.getString("to_asset"));
                    m.put("fromAmount", rs.getBigDecimal("from_amount"));
                    m.put("toAmount", rs.getBigDecimal("to_amount"));
                    m.put("status", rs.getString("status"));
                    m.put("reservationId", (UUID) rs.getObject("reservation_id"));
                    m.put("expiredTimestamp", rs.getLong("expired_timestamp_ms"));
                    return m;
                },
                orderId,
                accountId);
        if (row == null) {
            throw new BusinessException("ORDER_NOT_FOUND", "Unknown convert limit order", HttpStatus.BAD_REQUEST);
        }
        return row;
    }

    private List<String> convertibleAssets() {
        List<String> assets = new ArrayList<>();
        assets.add("BTC");
        assets.add("BNB");
        List<String> fromDust = jdbc.query(
                """
                SELECT r.asset_code
                FROM dust_asset_rates r
                JOIN assets a ON a.code = r.asset_code AND a.status = 'ENABLED'
                ORDER BY r.asset_code
                """,
                (rs, i) -> rs.getString(1));
        for (String a : fromDust) {
            if (!assets.contains(a)) {
                assets.add(a);
            }
        }
        // Ensure BTC/BNB enabled
        assets.removeIf(a -> {
            try {
                scaleOf(a);
                return false;
            } catch (BusinessException ex) {
                return true;
            }
        });
        return assets;
    }

    private Map<String, Object> pairLimits(String from, String to) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("fromAsset", from);
        m.put("toAsset", to);
        m.put("fromAssetMinAmount", plain(minAmount(from)));
        m.put("fromAssetMaxAmount", plain(maxAmount(from)));
        m.put("toAssetMinAmount", plain(minAmount(to)));
        m.put("toAssetMaxAmount", plain(maxAmount(to)));
        return m;
    }

    static BigDecimal minAmount(String asset) {
        return switch (asset) {
            case "BTC" -> new BigDecimal("0.0001");
            case "ETH" -> new BigDecimal("0.001");
            case "BNB" -> new BigDecimal("0.01");
            case "USDT" -> new BigDecimal("1");
            default -> new BigDecimal("0.01");
        };
    }

    static BigDecimal maxAmount(String asset) {
        return switch (asset) {
            case "BTC" -> new BigDecimal("50");
            case "ETH" -> new BigDecimal("500");
            case "BNB" -> new BigDecimal("5000");
            case "USDT" -> new BigDecimal("1000000");
            default -> new BigDecimal("100000");
        };
    }

    private void assertWithinLimits(String from, BigDecimal fromQty, String to, BigDecimal toQty) {
        if (fromQty.compareTo(minAmount(from)) < 0 || fromQty.compareTo(maxAmount(from)) > 0) {
            throw new BusinessException(
                    "CONVERT_LIMIT",
                    "fromAmount out of LOCAL convert limits for " + from,
                    HttpStatus.BAD_REQUEST);
        }
        if (toQty.compareTo(minAmount(to)) < 0 || toQty.compareTo(maxAmount(to)) > 0) {
            throw new BusinessException(
                    "CONVERT_LIMIT",
                    "toAmount out of LOCAL convert limits for " + to,
                    HttpStatus.BAD_REQUEST);
        }
    }

    private BigDecimal btcRate(String asset) {
        if ("BTC".equals(asset)) {
            return BigDecimal.ONE;
        }
        if ("BNB".equals(asset)) {
            return BNB_BTC;
        }
        BigDecimal rate = jdbc.query(
                "SELECT to_btc_rate FROM dust_asset_rates WHERE asset_code = ?",
                rs -> rs.next() ? rs.getBigDecimal(1) : null,
                asset);
        if (rate == null) {
            throw new BusinessException(
                    "PAIR_UNSUPPORTED", "No LOCAL convert rate for " + asset, HttpStatus.BAD_REQUEST);
        }
        return rate;
    }

    private int scaleOf(String assetCode) {
        Integer scale = jdbc.query(
                "SELECT precision_scale FROM assets WHERE code = ? AND status = 'ENABLED'",
                rs -> rs.next() ? rs.getInt(1) : null,
                assetCode);
        if (scale == null) {
            throw new BusinessException("ASSET_INVALID", "Asset not enabled: " + assetCode, HttpStatus.BAD_REQUEST);
        }
        return scale;
    }

    static long parseValidTimeMs(String validTime) {
        if (validTime == null || validTime.isBlank()) {
            return DEFAULT_VALID_MS;
        }
        String v = validTime.trim().toLowerCase();
        return switch (v) {
            case "10s" -> 10_000L;
            case "30s" -> 30_000L;
            case "1m" -> 60_000L;
            case "2m" -> 120_000L;
            default -> throw new BusinessException(
                    "INVALID_VALID_TIME", "validTime must be 10s|30s|1m|2m", HttpStatus.BAD_REQUEST);
        };
    }

    private static String plain(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString();
    }
}
