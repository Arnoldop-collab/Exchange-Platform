package com.exchange.core.wallet;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.LedgerModels.LedgerTxResult;
import com.exchange.core.ledger.Money;
import com.exchange.core.ledger.service.LedgerService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Binance Spot {@code GET /sapi/v1/asset/custody/transfer-history} (LOCAL).
 *
 * <p>Master-account style delegation history. LOCAL ops can seed Delegate/Undelegate with ledger
 * sim — not real custody / mainnet.
 */
@Service
public class CustodyTransferService {

    public static final String TYPE_DELEGATE = "Delegate";
    public static final String TYPE_UNDELEGATE = "Undelegate";
    private static final Set<String> TYPES = Set.of(TYPE_DELEGATE, TYPE_UNDELEGATE);
    private static final long MAX_WINDOW_MS = 90L * 24 * 60 * 60 * 1000;

    private final JdbcTemplate jdbc;
    private final LedgerService ledgerService;

    public CustodyTransferService(JdbcTemplate jdbc, LedgerService ledgerService) {
        this.jdbc = jdbc;
        this.ledgerService = ledgerService;
    }

    /**
     * Binance Spot {@code GET /sapi/v1/asset/custody/transfer-history}.
     * {@code email}, {@code startTime}, {@code endTime} required.
     */
    public Map<String, Object> transferHistory(
            UUID masterUserId,
            String email,
            Long startTime,
            Long endTime,
            String type,
            String asset,
            Integer current,
            Integer size) {
        if (email == null || email.isBlank()) {
            throw new BusinessException("EMAIL_REQUIRED", "email is required", HttpStatus.BAD_REQUEST);
        }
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
        String emailNorm = email.trim().toLowerCase(Locale.ROOT);
        String typeFilter = null;
        if (type != null && !type.isBlank()) {
            typeFilter = normalizeType(type);
        }
        int page = current == null || current < 1 ? 1 : current;
        int pageSize = size == null ? 10 : Math.min(100, Math.max(1, size));
        int offset = (page - 1) * pageSize;

        StringBuilder where = new StringBuilder(
                """
                WHERE master_user_id = ?
                  AND lower(email) = ?
                  AND create_time_ms >= ?
                  AND create_time_ms <= ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(masterUserId);
        args.add(emailNorm);
        args.add(startTime);
        args.add(endTime);
        if (typeFilter != null) {
            where.append(" AND transfer_type = ?");
            args.add(typeFilter);
        }
        if (asset != null && !asset.isBlank()) {
            where.append(" AND asset_code = ?");
            args.add(asset.trim().toUpperCase(Locale.ROOT));
        }

        Integer total = jdbc.query(
                "SELECT COUNT(*) FROM asset_custody_transfers " + where,
                rs -> rs.next() ? rs.getInt(1) : 0,
                args.toArray());

        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add(offset);
        List<Map<String, Object>> rows = jdbc.query(
                """
                SELECT client_tran_id, transfer_type, asset_code, amount, create_time_ms
                FROM asset_custody_transfers
                """
                        + where
                        + " ORDER BY create_time_ms DESC, id DESC LIMIT ? OFFSET ?",
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("clientTranId", rs.getString("client_tran_id"));
                    m.put("transferType", rs.getString("transfer_type"));
                    m.put("asset", rs.getString("asset_code"));
                    m.put("amount", plain(rs.getBigDecimal("amount")));
                    m.put("time", rs.getLong("create_time_ms"));
                    return m;
                },
                pageArgs.toArray());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("total", total == null ? 0 : total);
        out.put("rows", rows);
        return out;
    }

    /**
     * LOCAL ops: seed Delegate (debit) or Undelegate (credit). Idempotent via {@code clientTranId}.
     */
    @Transactional
    public Map<String, Object> apply(
            UUID masterUserId,
            UUID accountId,
            String email,
            String type,
            String asset,
            BigDecimal amount,
            String clientTranId) {
        if (email == null || email.isBlank()) {
            throw new BusinessException("EMAIL_REQUIRED", "email is required", HttpStatus.BAD_REQUEST);
        }
        if (asset == null || asset.isBlank()) {
            throw new BusinessException("ASSET_REQUIRED", "asset is required", HttpStatus.BAD_REQUEST);
        }
        if (amount == null || amount.signum() <= 0) {
            throw new BusinessException("INVALID_AMOUNT", "amount must be positive", HttpStatus.BAD_REQUEST);
        }
        String transferType = normalizeType(type);
        String assetCode = asset.trim().toUpperCase(Locale.ROOT);
        String emailNorm = email.trim().toLowerCase(Locale.ROOT);
        String clientId = (clientTranId == null || clientTranId.isBlank())
                ? "custody:" + UUID.randomUUID().toString().replace("-", "")
                : clientTranId.trim();
        if (clientId.length() > 128) {
            throw new BusinessException("INVALID_CLIENT_TRAN_ID", "clientTranId too long", HttpStatus.BAD_REQUEST);
        }

        Map<String, Object> existing = loadByClient(masterUserId, clientId);
        if (existing != null) {
            existing.put("reused", true);
            return existing;
        }

        int scale = scaleOf(assetCode);
        BigDecimal qty = Money.normalize(amount, scale);
        String idem = "custody:" + masterUserId + ":" + clientId;
        LedgerTxResult tx;
        if (TYPE_DELEGATE.equals(transferType)) {
            tx = ledgerService.simulateWithdraw(accountId, assetCode, qty, idem);
        } else {
            tx = ledgerService.simulateDeposit(accountId, assetCode, qty, idem);
        }
        if (tx.reused()) {
            Map<String, Object> again = loadByClient(masterUserId, clientId);
            if (again != null) {
                again.put("reused", true);
                return again;
            }
        }

        long now = System.currentTimeMillis();
        Long id = jdbc.query(
                """
                INSERT INTO asset_custody_transfers (
                    master_user_id, account_id, email, transfer_type, asset_code, amount,
                    client_tran_id, ledger_tx_id, create_time_ms)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                RETURNING id
                """,
                rs -> rs.next() ? rs.getLong(1) : null,
                masterUserId,
                accountId,
                emailNorm,
                transferType,
                assetCode,
                qty,
                clientId,
                tx.txId(),
                now);
        if (id == null) {
            Map<String, Object> raced = loadByClient(masterUserId, clientId);
            if (raced != null) {
                raced.put("reused", true);
                return raced;
            }
            throw new IllegalStateException("Failed to persist custody transfer");
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("clientTranId", clientId);
        out.put("transferType", transferType);
        out.put("asset", assetCode);
        out.put("amount", plain(qty));
        out.put("time", now);
        out.put("reused", false);
        return out;
    }

    private Map<String, Object> loadByClient(UUID masterUserId, String clientTranId) {
        return jdbc.query(
                """
                SELECT client_tran_id, transfer_type, asset_code, amount, create_time_ms
                FROM asset_custody_transfers
                WHERE master_user_id = ? AND client_tran_id = ?
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("clientTranId", rs.getString("client_tran_id"));
                    m.put("transferType", rs.getString("transfer_type"));
                    m.put("asset", rs.getString("asset_code"));
                    m.put("amount", plain(rs.getBigDecimal("amount")));
                    m.put("time", rs.getLong("create_time_ms"));
                    return m;
                },
                masterUserId,
                clientTranId);
    }

    private static String normalizeType(String type) {
        if (type == null || type.isBlank()) {
            throw new BusinessException(
                    "TYPE_REQUIRED", "type must be Delegate or Undelegate", HttpStatus.BAD_REQUEST);
        }
        String t = type.trim();
        for (String allowed : TYPES) {
            if (allowed.equalsIgnoreCase(t)) {
                return allowed;
            }
        }
        throw new BusinessException(
                "INVALID_TYPE", "type must be Delegate or Undelegate", HttpStatus.BAD_REQUEST);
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
