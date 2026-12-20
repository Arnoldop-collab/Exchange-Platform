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
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Binance Spot {@code POST /sapi/v1/asset/convert-transfer} and
 * {@code GET /sapi/v1/asset/convert-transfer/queryByPage} (LOCAL).
 *
 * <p>LOCAL supports 1:1 stable pairs {@code USDT↔USDC} on MAIN (SPOT) or CARD (FUNDING).
 */
@Service
public class ConvertTransferService {

    static final int TYPE_CONVERT_TRANSFER = 244;
    private static final long MAX_WINDOW_MS = 90L * 24 * 60 * 60 * 1000;
    private static final int MIN_CLIENT_TRAN_LEN = 20;
    private static final Set<String> STABLES = Set.of("USDT", "USDC");

    private final JdbcTemplate jdbc;
    private final LedgerService ledgerService;
    private final AssetTransferService assetTransferService;

    public ConvertTransferService(
            JdbcTemplate jdbc, LedgerService ledgerService, AssetTransferService assetTransferService) {
        this.jdbc = jdbc;
        this.ledgerService = ledgerService;
        this.assetTransferService = assetTransferService;
    }

    /**
     * Binance Spot {@code POST /sapi/v1/asset/convert-transfer}.
     * Replays original row when {@code clientTranId} was used before.
     */
    @Transactional
    public Map<String, Object> convertTransfer(
            UUID userId,
            String clientTranId,
            String asset,
            BigDecimal amount,
            String targetAsset,
            String accountType) {
        if (clientTranId == null || clientTranId.isBlank()) {
            throw new BusinessException(
                    "CLIENT_TRAN_REQUIRED", "clientTranId is required", HttpStatus.BAD_REQUEST);
        }
        String clientId = clientTranId.trim();
        if (clientId.length() < MIN_CLIENT_TRAN_LEN) {
            throw new BusinessException(
                    "INVALID_CLIENT_TRAN",
                    "clientTranId min length is " + MIN_CLIENT_TRAN_LEN,
                    HttpStatus.BAD_REQUEST);
        }
        Map<String, Object> existing = findByClientTran(userId, clientId);
        if (existing != null) {
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("tranId", existing.get("tranId"));
            out.put("status", existing.get("status"));
            out.put("reused", true);
            return out;
        }
        if (asset == null || asset.isBlank() || targetAsset == null || targetAsset.isBlank()) {
            throw new BusinessException(
                    "ASSET_REQUIRED", "asset and targetAsset are required", HttpStatus.BAD_REQUEST);
        }
        String from = asset.trim().toUpperCase();
        String to = targetAsset.trim().toUpperCase();
        assertStablePair(from, to);
        if (amount == null || amount.signum() <= 0) {
            throw new BusinessException(
                    "INVALID_AMOUNT", "amount must be positive", HttpStatus.BAD_REQUEST);
        }

        String acctType = normalizeAccountType(accountType);
        UUID accountId = resolveAccount(userId, acctType);
        int scale = Math.max(scaleOf(from), scaleOf(to));
        BigDecimal qty = Money.normalize(amount, scale);

        String idem = "cvt-xfer:" + userId + ":" + clientId;
        LedgerTxResult tx = ledgerService.convertSpot(accountId, from, qty, to, qty, idem);

        Long tranId;
        try {
            tranId = jdbc.query(
                    """
                    INSERT INTO asset_convert_transfers (
                        user_id, account_id, account_type, deducted_asset, deducted_amount,
                        target_asset, target_amount, transfer_type, status, client_tran_id,
                        ledger_tx_id, create_time_ms)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'S', ?, ?, ?)
                    RETURNING id
                    """,
                    rs -> rs.next() ? rs.getLong(1) : null,
                    userId,
                    accountId,
                    acctType,
                    from,
                    qty,
                    to,
                    qty,
                    TYPE_CONVERT_TRANSFER,
                    clientId,
                    tx.txId(),
                    System.currentTimeMillis());
        } catch (DuplicateKeyException ex) {
            Map<String, Object> raced = findByClientTran(userId, clientId);
            if (raced == null) {
                throw ex;
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("tranId", raced.get("tranId"));
            out.put("status", raced.get("status"));
            out.put("reused", true);
            return out;
        }
        if (tranId == null) {
            throw new IllegalStateException("Failed to persist convert-transfer");
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("tranId", tranId);
        out.put("status", "S");
        return out;
    }

    /**
     * Binance Spot {@code GET /sapi/v1/asset/convert-transfer/queryByPage}.
     * {@code startTime}/{@code endTime} required; window ≤ 90 days.
     */
    public Map<String, Object> queryByPage(
            UUID userId,
            Long tranId,
            String asset,
            Long startTime,
            Long endTime,
            String accountType,
            Integer current,
            Integer size) {
        if (startTime == null || endTime == null) {
            throw new BusinessException(
                    "TIME_REQUIRED", "startTime and endTime are required", HttpStatus.BAD_REQUEST);
        }
        if (startTime > endTime) {
            throw new BusinessException(
                    "INVALID_TIME", "startTime must be <= endTime", HttpStatus.BAD_REQUEST);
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
                WHERE user_id = ?
                  AND create_time_ms >= ?
                  AND create_time_ms <= ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(userId);
        args.add(startTime);
        args.add(endTime);
        if (tranId != null) {
            where.append(" AND id = ?");
            args.add(tranId);
        }
        if (asset != null && !asset.isBlank()) {
            where.append(" AND (deducted_asset = ? OR target_asset = ?)");
            String a = asset.trim().toUpperCase();
            args.add(a);
            args.add(a);
        }
        if (accountType != null && !accountType.isBlank()) {
            where.append(" AND account_type = ?");
            args.add(normalizeAccountType(accountType));
        }

        Integer total = jdbc.query(
                "SELECT COUNT(*) FROM asset_convert_transfers " + where,
                rs -> rs.next() ? rs.getInt(1) : 0,
                args.toArray());

        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add(offset);
        List<Map<String, Object>> rows = jdbc.query(
                """
                SELECT id, transfer_type, create_time_ms, deducted_asset, deducted_amount,
                       target_asset, target_amount, status, account_type
                FROM asset_convert_transfers
                """
                        + where
                        + " ORDER BY create_time_ms DESC, id DESC LIMIT ? OFFSET ?",
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("tranId", rs.getLong("id"));
                    m.put("type", rs.getInt("transfer_type"));
                    m.put("time", rs.getLong("create_time_ms"));
                    m.put("deductedAsset", rs.getString("deducted_asset"));
                    m.put("deductedAmount", plain(rs.getBigDecimal("deducted_amount")));
                    m.put("targetAsset", rs.getString("target_asset"));
                    m.put("targetAmount", plain(rs.getBigDecimal("target_amount")));
                    m.put("status", rs.getString("status"));
                    m.put("accountType", rs.getString("account_type"));
                    return m;
                },
                pageArgs.toArray());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("total", total == null ? 0 : total);
        out.put("rows", rows);
        return out;
    }

    private Map<String, Object> findByClientTran(UUID userId, String clientTranId) {
        return jdbc.query(
                """
                SELECT id, status FROM asset_convert_transfers
                WHERE user_id = ? AND client_tran_id = ?
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("tranId", rs.getLong("id"));
                    m.put("status", rs.getString("status"));
                    return m;
                },
                userId,
                clientTranId);
    }

    private UUID resolveAccount(UUID userId, String accountType) {
        if ("CARD".equals(accountType)) {
            return assetTransferService.ensureFundingAccount(userId);
        }
        UUID spot = jdbc.query(
                """
                SELECT id FROM accounts
                WHERE user_id = ? AND account_type = 'SPOT' AND mode = 'LOCAL' AND status = 'ACTIVE'
                LIMIT 1
                """,
                rs -> rs.next() ? (UUID) rs.getObject(1) : null,
                userId);
        if (spot == null) {
            throw new BusinessException("ACCOUNT_MISSING", "Spot account missing", HttpStatus.NOT_FOUND);
        }
        return spot;
    }

    private static String normalizeAccountType(String accountType) {
        if (accountType == null || accountType.isBlank()) {
            return "MAIN";
        }
        String t = accountType.trim().toUpperCase();
        if ("MAIN".equals(t) || "CARD".equals(t)) {
            return t;
        }
        throw new BusinessException(
                "INVALID_ACCOUNT_TYPE", "accountType must be MAIN or CARD", HttpStatus.BAD_REQUEST);
    }

    private static void assertStablePair(String from, String to) {
        if (from.equals(to)) {
            throw new BusinessException(
                    "INVALID_CONVERT", "asset and targetAsset must differ", HttpStatus.BAD_REQUEST);
        }
        if (!STABLES.contains(from) || !STABLES.contains(to)) {
            throw new BusinessException(
                    "PAIR_UNSUPPORTED",
                    "LOCAL convert-transfer supports USDT↔USDC only",
                    HttpStatus.BAD_REQUEST);
        }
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
