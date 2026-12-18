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
 * Binance Spot {@code GET /sapi/v1/asset/ledger-transfer/cloud-mining/queryByPage} (LOCAL).
 *
 * <p>type 248 = payment (debit), 249 = refund (credit). Only SUCCESS ({@code S}) rows are stored.
 */
@Service
public class CloudMiningLedgerService {

    public static final int TYPE_PAYMENT = 248;
    public static final int TYPE_REFUND = 249;
    private static final long MAX_WINDOW_MS = 90L * 24 * 60 * 60 * 1000;

    private final JdbcTemplate jdbc;
    private final LedgerService ledgerService;

    public CloudMiningLedgerService(JdbcTemplate jdbc, LedgerService ledgerService) {
        this.jdbc = jdbc;
        this.ledgerService = ledgerService;
    }

    /**
     * Query SUCCESS cloud-mining payment/refund rows.
     * {@code endTime} is exclusive (Binance public semantics).
     */
    public Map<String, Object> queryByPage(
            UUID accountId,
            Long startTime,
            Long endTime,
            Long tranId,
            String clientTranId,
            String asset,
            Integer current,
            Integer size) {
        if (startTime == null || endTime == null) {
            throw new BusinessException(
                    "TIME_REQUIRED", "startTime and endTime are required", HttpStatus.BAD_REQUEST);
        }
        if (startTime >= endTime) {
            throw new BusinessException(
                    "INVALID_TIME", "startTime must be < endTime (end exclusive)", HttpStatus.BAD_REQUEST);
        }
        if (endTime - startTime > MAX_WINDOW_MS) {
            throw new BusinessException(
                    "INVALID_TIME_RANGE", "time range must be <= 90 days", HttpStatus.BAD_REQUEST);
        }
        int page = current == null || current < 1 ? 1 : current;
        int pageSize = size == null ? 10 : Math.min(100, Math.max(1, size));
        int offset = (page - 1) * pageSize;

        StringBuilder where = new StringBuilder(
                """
                WHERE account_id = ?
                  AND status = 'S'
                  AND create_time_ms >= ?
                  AND create_time_ms < ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(accountId);
        args.add(startTime);
        args.add(endTime);
        if (tranId != null) {
            where.append(" AND id = ?");
            args.add(tranId);
        }
        if (clientTranId != null && !clientTranId.isBlank()) {
            where.append(" AND client_tran_id = ?");
            args.add(clientTranId.trim());
        }
        if (asset != null && !asset.isBlank()) {
            where.append(" AND asset_code = ?");
            args.add(asset.trim().toUpperCase());
        }

        Integer total = jdbc.query(
                "SELECT COUNT(*) FROM asset_cloud_mining_transfers " + where,
                rs -> rs.next() ? rs.getInt(1) : 0,
                args.toArray());

        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add(offset);
        List<Map<String, Object>> rows = jdbc.query(
                """
                SELECT id, create_time_ms, transfer_type, asset_code, amount, status
                FROM asset_cloud_mining_transfers
                """
                        + where
                        + " ORDER BY create_time_ms DESC, id DESC LIMIT ? OFFSET ?",
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("createTime", rs.getLong("create_time_ms"));
                    m.put("tranId", rs.getLong("id"));
                    m.put("type", rs.getInt("transfer_type"));
                    m.put("asset", rs.getString("asset_code"));
                    m.put("amount", plain(rs.getBigDecimal("amount")));
                    m.put("status", rs.getString("status"));
                    return m;
                },
                pageArgs.toArray());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("total", total == null ? 0 : total);
        out.put("rows", rows);
        return out;
    }

    /**
     * LOCAL ops: apply payment (248) or refund (249). Idempotent via {@code clientTranId}.
     */
    @Transactional
    public Map<String, Object> apply(
            UUID userId,
            UUID accountId,
            String asset,
            BigDecimal amount,
            int type,
            String clientTranId) {
        if (asset == null || asset.isBlank()) {
            throw new BusinessException("ASSET_REQUIRED", "asset is required", HttpStatus.BAD_REQUEST);
        }
        if (amount == null || amount.signum() <= 0) {
            throw new BusinessException("INVALID_AMOUNT", "amount must be positive", HttpStatus.BAD_REQUEST);
        }
        if (type != TYPE_PAYMENT && type != TYPE_REFUND) {
            throw new BusinessException(
                    "INVALID_TYPE", "type must be 248 (payment) or 249 (refund)", HttpStatus.BAD_REQUEST);
        }
        String assetCode = asset.trim().toUpperCase();
        String clientId = (clientTranId == null || clientTranId.isBlank())
                ? "cm:" + UUID.randomUUID().toString().replace("-", "")
                : clientTranId.trim();
        if (clientId.length() > 128) {
            throw new BusinessException("INVALID_CLIENT_TRAN_ID", "clientTranId too long", HttpStatus.BAD_REQUEST);
        }

        Map<String, Object> existing = loadByClient(accountId, clientId);
        if (existing != null) {
            existing.put("reused", true);
            return existing;
        }

        String idem = "cloudmine:" + accountId + ":" + clientId;
        LedgerTxResult tx;
        if (type == TYPE_PAYMENT) {
            tx = ledgerService.simulateWithdraw(accountId, assetCode, amount, idem);
        } else {
            tx = ledgerService.simulateDeposit(accountId, assetCode, amount, idem);
        }
        if (tx.reused()) {
            Map<String, Object> again = loadByClient(accountId, clientId);
            if (again != null) {
                again.put("reused", true);
                return again;
            }
        }

        long now = System.currentTimeMillis();
        int scale = scaleOf(assetCode);
        BigDecimal qty = Money.normalize(amount, scale);
        Long id = jdbc.query(
                """
                INSERT INTO asset_cloud_mining_transfers (
                    account_id, user_id, asset_code, amount, transfer_type, status,
                    client_tran_id, ledger_tx_id, create_time_ms)
                VALUES (?, ?, ?, ?, ?, 'S', ?, ?, ?)
                RETURNING id
                """,
                rs -> rs.next() ? rs.getLong(1) : null,
                accountId,
                userId,
                assetCode,
                qty,
                type,
                clientId,
                tx.txId(),
                now);
        if (id == null) {
            Map<String, Object> raced = loadByClient(accountId, clientId);
            if (raced != null) {
                raced.put("reused", true);
                return raced;
            }
            throw new IllegalStateException("Failed to persist cloud-mining transfer");
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("tranId", id);
        out.put("clientTranId", clientId);
        out.put("type", type);
        out.put("asset", assetCode);
        out.put("amount", plain(qty));
        out.put("status", "S");
        out.put("createTime", now);
        out.put("reused", false);
        return out;
    }

    private Map<String, Object> loadByClient(UUID accountId, String clientTranId) {
        return jdbc.query(
                """
                SELECT id, create_time_ms, transfer_type, asset_code, amount, status, client_tran_id
                FROM asset_cloud_mining_transfers
                WHERE account_id = ? AND client_tran_id = ?
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("tranId", rs.getLong("id"));
                    m.put("clientTranId", rs.getString("client_tran_id"));
                    m.put("type", rs.getInt("transfer_type"));
                    m.put("asset", rs.getString("asset_code"));
                    m.put("amount", plain(rs.getBigDecimal("amount")));
                    m.put("status", rs.getString("status"));
                    m.put("createTime", rs.getLong("create_time_ms"));
                    return m;
                },
                accountId,
                clientTranId);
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
