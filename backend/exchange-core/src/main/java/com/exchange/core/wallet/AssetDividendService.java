package com.exchange.core.wallet;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.LedgerModels.LedgerTxResult;
import com.exchange.core.ledger.Money;
import com.exchange.core.ledger.service.LedgerService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Binance Spot asset dividend records (LOCAL).
 * Credits/clawbacks are ops-driven simulations — not mainnet airdrop custody.
 */
@Service
public class AssetDividendService {

    private static final long MAX_WINDOW_MS = 180L * 24 * 60 * 60 * 1000;

    private final JdbcTemplate jdbc;
    private final LedgerService ledgerService;

    public AssetDividendService(JdbcTemplate jdbc, LedgerService ledgerService) {
        this.jdbc = jdbc;
        this.ledgerService = ledgerService;
    }

    /**
     * Binance Spot {@code GET /sapi/v1/asset/assetDividend}.
     * Window ≤ 180 days; default limit 20, max 500.
     */
    public Map<String, Object> list(
            UUID accountId, String asset, Long startTime, Long endTime, Integer limit) {
        long now = System.currentTimeMillis();
        long end = endTime != null ? endTime : now;
        long start = startTime != null ? startTime : end - MAX_WINDOW_MS;
        if (start > end) {
            throw new BusinessException("INVALID_TIME", "startTime must be <= endTime", HttpStatus.BAD_REQUEST);
        }
        if (end - start > MAX_WINDOW_MS) {
            throw new BusinessException(
                    "INVALID_TIME", "Query window must be within 180 days", HttpStatus.BAD_REQUEST);
        }
        int lim = limit == null ? 20 : Math.min(500, Math.max(1, limit));

        StringBuilder sql = new StringBuilder(
                """
                SELECT id, asset_code, amount, direction, en_info, div_time_ms
                FROM asset_dividends
                WHERE account_id = ?
                  AND div_time_ms >= ? AND div_time_ms <= ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(accountId);
        args.add(start);
        args.add(end);
        if (asset != null && !asset.isBlank()) {
            sql.append(" AND asset_code = ?");
            args.add(asset.trim().toUpperCase());
        }
        sql.append(" ORDER BY div_time_ms DESC, id DESC LIMIT ?");
        args.add(lim);

        List<Map<String, Object>> rows = jdbc.query(
                sql.toString(),
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    long id = rs.getLong("id");
                    m.put("id", id);
                    m.put("amount", plain(rs.getBigDecimal("amount")));
                    m.put("asset", rs.getString("asset_code"));
                    m.put("divTime", rs.getLong("div_time_ms"));
                    m.put("enInfo", rs.getString("en_info"));
                    m.put("tranId", id);
                    m.put("direction", (int) rs.getShort("direction"));
                    return m;
                },
                args.toArray());

        // total = matching count (Binance returns total matching filter, not just page size)
        StringBuilder countSql = new StringBuilder(
                """
                SELECT COUNT(*) FROM asset_dividends
                WHERE account_id = ? AND div_time_ms >= ? AND div_time_ms <= ?
                """);
        List<Object> countArgs = new ArrayList<>();
        countArgs.add(accountId);
        countArgs.add(start);
        countArgs.add(end);
        if (asset != null && !asset.isBlank()) {
            countSql.append(" AND asset_code = ?");
            countArgs.add(asset.trim().toUpperCase());
        }
        Integer total = jdbc.query(
                countSql.toString(),
                rs -> rs.next() ? rs.getInt(1) : 0,
                countArgs.toArray());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("rows", rows);
        out.put("total", total == null ? 0 : total);
        return out;
    }

    /**
     * LOCAL ops: credit (+1) or clawback (-1) a dividend to a SPOT account.
     * Idempotent via {@code idempotencyKey}.
     */
    @Transactional
    public Map<String, Object> apply(
            UUID userId,
            UUID accountId,
            String asset,
            BigDecimal amount,
            int direction,
            String enInfo,
            String idempotencyKey) {
        if (asset == null || asset.isBlank()) {
            throw new BusinessException("ASSET_REQUIRED", "asset is required", HttpStatus.BAD_REQUEST);
        }
        if (amount == null || amount.signum() <= 0) {
            throw new BusinessException("INVALID_AMOUNT", "amount must be positive", HttpStatus.BAD_REQUEST);
        }
        if (direction != 1 && direction != -1) {
            throw new BusinessException("INVALID_DIRECTION", "direction must be 1 or -1", HttpStatus.BAD_REQUEST);
        }
        String assetCode = asset.trim().toUpperCase();
        String info = enInfo == null || enInfo.isBlank() ? "LOCAL distribution" : enInfo.trim();
        if (info.length() > 256) {
            info = info.substring(0, 256);
        }
        String key = (idempotencyKey == null || idempotencyKey.isBlank())
                ? "div:" + accountId + ":" + UUID.randomUUID()
                : "div:" + accountId + ":" + idempotencyKey.trim();

        Map<String, Object> existing = loadByIdempotency(key);
        if (existing != null) {
            existing.put("reused", true);
            return existing;
        }

        LedgerTxResult tx = ledgerService.applyDividend(accountId, assetCode, amount, direction, key);
        if (tx.reused()) {
            Map<String, Object> again = loadByIdempotency(key);
            if (again != null) {
                again.put("reused", true);
                return again;
            }
        }

        long divTime = System.currentTimeMillis();
        int scale = scaleOf(assetCode);
        Long id = jdbc.query(
                """
                INSERT INTO asset_dividends (
                    account_id, user_id, asset_code, amount, direction, en_info,
                    div_time_ms, ledger_tx_id, idempotency_key)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                RETURNING id
                """,
                rs -> rs.next() ? rs.getLong(1) : null,
                accountId,
                userId,
                assetCode,
                Money.normalize(amount, scale),
                direction,
                info,
                divTime,
                tx.txId(),
                key);
        if (id == null) {
            throw new IllegalStateException("Failed to persist asset dividend");
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", id);
        out.put("tranId", id);
        out.put("asset", assetCode);
        out.put("amount", plain(Money.normalize(amount, scale)));
        out.put("direction", direction);
        out.put("enInfo", info);
        out.put("divTime", divTime);
        out.put("reused", false);
        return out;
    }

    private Map<String, Object> loadByIdempotency(String key) {
        return jdbc.query(
                """
                SELECT id, asset_code, amount, direction, en_info, div_time_ms
                FROM asset_dividends
                WHERE idempotency_key = ?
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    Map<String, Object> m = new LinkedHashMap<>();
                    long id = rs.getLong("id");
                    m.put("id", id);
                    m.put("tranId", id);
                    m.put("asset", rs.getString("asset_code"));
                    m.put("amount", plain(rs.getBigDecimal("amount")));
                    m.put("direction", (int) rs.getShort("direction"));
                    m.put("enInfo", rs.getString("en_info"));
                    m.put("divTime", rs.getLong("div_time_ms"));
                    return m;
                },
                key);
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

    private static String plain(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString();
    }
}
