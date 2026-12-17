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
 * Binance Spot Convert (LOCAL): getQuote / acceptQuote / orderStatus / exchangeInfo / tradeFlow.
 * Ratios use simulated BTC-pivot rates — not live market prices.
 */
@Service
public class ConvertService {

    static final BigDecimal BNB_BTC = new BigDecimal("0.002");
    private static final long DEFAULT_VALID_MS = 10_000L;
    private static final long TRADE_FLOW_MAX_WINDOW_MS = 30L * 24 * 60 * 60 * 1000;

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
                FROM convert_orders
                WHERE account_id = ?
                  AND create_time_ms >= ? AND create_time_ms <= ?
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
