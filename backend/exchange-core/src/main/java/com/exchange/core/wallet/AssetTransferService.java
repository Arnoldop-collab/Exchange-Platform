package com.exchange.core.wallet;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.LedgerModels.BalanceView;
import com.exchange.core.ledger.LedgerModels.LedgerTxResult;
import com.exchange.core.ledger.Money;
import com.exchange.core.ledger.service.LedgerService;
import java.math.BigDecimal;
import java.math.RoundingMode;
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
 * Binance Spot MAIN_FUNDING / FUNDING_MAIN transfers (LOCAL).
 * Futures/margin universal transfer types are rejected.
 */
@Service
public class AssetTransferService {

    public static final String TYPE_MAIN_FUNDING = "MAIN_FUNDING";
    public static final String TYPE_FUNDING_MAIN = "FUNDING_MAIN";
    private static final Set<String> SUPPORTED =
            Set.of(TYPE_MAIN_FUNDING, TYPE_FUNDING_MAIN);

    private final JdbcTemplate jdbc;
    private final LedgerService ledgerService;
    private final CapitalConfigService capitalConfigService;
    private final AssetWalletService assetWalletService;

    public AssetTransferService(
            JdbcTemplate jdbc,
            LedgerService ledgerService,
            CapitalConfigService capitalConfigService,
            AssetWalletService assetWalletService) {
        this.jdbc = jdbc;
        this.ledgerService = ledgerService;
        this.capitalConfigService = capitalConfigService;
        this.assetWalletService = assetWalletService;
    }

    /** Ensure LOCAL FUNDING account exists for the user (lazy create). */
    @Transactional
    public UUID ensureFundingAccount(UUID userId) {
        UUID existing = findAccount(userId, "FUNDING");
        if (existing != null) {
            return existing;
        }
        UUID id = UUID.randomUUID();
        try {
            jdbc.update(
                    """
                    INSERT INTO accounts (id, user_id, account_type, mode, status)
                    VALUES (?, ?, 'FUNDING', 'LOCAL', 'ACTIVE')
                    """,
                    id,
                    userId);
            return id;
        } catch (DuplicateKeyException ex) {
            UUID again = findAccount(userId, "FUNDING");
            if (again == null) {
                throw new BusinessException(
                        "ACCOUNT_MISSING", "Funding account missing", HttpStatus.INTERNAL_SERVER_ERROR);
            }
            return again;
        }
    }

    /**
     * Binance Spot {@code POST /sapi/v1/asset/transfer} — LOCAL: MAIN_FUNDING / FUNDING_MAIN only.
     */
    @Transactional
    public Map<String, Object> transfer(
            UUID userId, String type, String asset, BigDecimal amount, String idempotencyKey) {
        if (type == null || type.isBlank()) {
            throw new BusinessException("TYPE_REQUIRED", "type is required", HttpStatus.BAD_REQUEST);
        }
        String transferType = type.trim().toUpperCase();
        if (!SUPPORTED.contains(transferType)) {
            throw new BusinessException(
                    "TRANSFER_TYPE_UNSUPPORTED",
                    "Only MAIN_FUNDING and FUNDING_MAIN are supported in LOCAL (futures/margin deferred)",
                    HttpStatus.BAD_REQUEST);
        }
        if (asset == null || asset.isBlank()) {
            throw new BusinessException("ASSET_REQUIRED", "asset is required", HttpStatus.BAD_REQUEST);
        }
        String assetCode = asset.trim().toUpperCase();
        if (amount == null || amount.signum() <= 0) {
            throw new BusinessException("INVALID_AMOUNT", "amount must be positive", HttpStatus.BAD_REQUEST);
        }

        UUID spotId = requireAccount(userId, "SPOT");
        UUID fundingId = ensureFundingAccount(userId);

        String key = (idempotencyKey == null || idempotencyKey.isBlank())
                ? "xfer:" + userId + ":" + UUID.randomUUID()
                : "xfer:" + userId + ":" + idempotencyKey.trim();

        Map<String, Object> reused = loadByIdempotency(key);
        if (reused != null) {
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("tranId", reused.get("id"));
            out.put("reused", true);
            return out;
        }

        UUID fromId;
        UUID toId;
        if (TYPE_MAIN_FUNDING.equals(transferType)) {
            fromId = spotId;
            toId = fundingId;
        } else {
            fromId = fundingId;
            toId = spotId;
        }

        LedgerTxResult tx = ledgerService.walletTransfer(
                fromId, toId, assetCode, amount, "WALLET_TRANSFER", transferType + ":" + assetCode, key);

        if (tx.reused()) {
            Map<String, Object> existing = loadByIdempotency(key);
            if (existing != null) {
                Map<String, Object> out = new LinkedHashMap<>();
                out.put("tranId", existing.get("id"));
                out.put("reused", true);
                return out;
            }
        }

        long now = System.currentTimeMillis();
        Long tranId = jdbc.query(
                """
                INSERT INTO asset_transfers (
                    user_id, from_account_id, to_account_id, transfer_type, asset_code,
                    amount, status, ledger_tx_id, idempotency_key, created_at_ms)
                VALUES (?, ?, ?, ?, ?, ?, 'CONFIRMED', ?, ?, ?)
                RETURNING id
                """,
                rs -> rs.next() ? rs.getLong(1) : null,
                userId,
                fromId,
                toId,
                transferType,
                assetCode,
                Money.normalize(amount, scaleOf(assetCode)),
                tx.txId(),
                key,
                now);
        if (tranId == null) {
            throw new IllegalStateException("Failed to persist asset transfer");
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("tranId", tranId);
        out.put("reused", false);
        return out;
    }

    /**
     * Binance Spot {@code GET /sapi/v1/asset/transfer}.
     * Default window: last 7 days when start/end omitted.
     */
    public Map<String, Object> transferHistory(
            UUID userId,
            String type,
            Long startTime,
            Long endTime,
            Integer current,
            Integer size) {
        if (type == null || type.isBlank()) {
            throw new BusinessException("TYPE_REQUIRED", "type is required", HttpStatus.BAD_REQUEST);
        }
        String transferType = type.trim().toUpperCase();
        if (!SUPPORTED.contains(transferType)) {
            throw new BusinessException(
                    "TRANSFER_TYPE_UNSUPPORTED",
                    "Only MAIN_FUNDING and FUNDING_MAIN are supported in LOCAL",
                    HttpStatus.BAD_REQUEST);
        }

        long now = System.currentTimeMillis();
        long end = endTime != null ? endTime : now;
        long start = startTime != null ? startTime : end - 7L * 24 * 60 * 60 * 1000;
        if (start > end) {
            throw new BusinessException("INVALID_TIME", "startTime must be <= endTime", HttpStatus.BAD_REQUEST);
        }
        // Binance: support query within last 6 months
        long sixMonths = 183L * 24 * 60 * 60 * 1000;
        if (end - start > sixMonths) {
            throw new BusinessException(
                    "INVALID_TIME", "Query window must be within 6 months", HttpStatus.BAD_REQUEST);
        }

        int page = current == null || current < 1 ? 1 : current;
        int pageSize = size == null ? 10 : Math.min(100, Math.max(1, size));
        int offset = (page - 1) * pageSize;

        Integer total = jdbc.query(
                """
                SELECT COUNT(*) FROM asset_transfers
                WHERE user_id = ? AND transfer_type = ?
                  AND created_at_ms >= ? AND created_at_ms <= ?
                """,
                rs -> rs.next() ? rs.getInt(1) : 0,
                userId,
                transferType,
                start,
                end);

        List<Map<String, Object>> rows = jdbc.query(
                """
                SELECT id, asset_code, amount, transfer_type, status, created_at_ms
                FROM asset_transfers
                WHERE user_id = ? AND transfer_type = ?
                  AND created_at_ms >= ? AND created_at_ms <= ?
                ORDER BY created_at_ms DESC
                LIMIT ? OFFSET ?
                """,
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("asset", rs.getString("asset_code"));
                    m.put("amount", plain(rs.getBigDecimal("amount")));
                    m.put("type", rs.getString("transfer_type"));
                    m.put("status", rs.getString("status"));
                    m.put("tranId", rs.getLong("id"));
                    m.put("timestamp", rs.getLong("created_at_ms"));
                    return m;
                },
                userId,
                transferType,
                start,
                end,
                pageSize,
                offset);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("total", total == null ? 0 : total);
        out.put("rows", rows);
        return out;
    }

    /**
     * Binance Spot {@code POST /sapi/v1/asset/get-funding-asset}.
     *
     * <p>{@code withdrawing} is Pending Top-Up (status 7) for the Funding account.
     * {@code btcValuation} uses the same LOCAL rates as getUserAsset when requested.
     */
    public List<Map<String, Object>> getFundingAsset(UUID userId, String asset, boolean needBtcValuation) {
        UUID fundingId = ensureFundingAccount(userId);
        String filter = asset == null || asset.isBlank() ? null : asset.trim().toUpperCase();
        if (filter != null) {
            Integer ok = jdbc.query(
                    "SELECT 1 FROM assets WHERE code = ? AND status = 'ENABLED'",
                    rs -> rs.next() ? 1 : null,
                    filter);
            if (ok == null) {
                throw new BusinessException("ASSET_NOT_FOUND", "Unknown asset: " + filter, HttpStatus.BAD_REQUEST);
            }
        }
        Map<String, BigDecimal> withdrawingByCoin = capitalConfigService.pendingWithdrawingByAccount(fundingId);
        Map<String, BigDecimal> btcRates = needBtcValuation ? assetWalletService.btcValuationRates() : Map.of();
        List<Map<String, Object>> out = new ArrayList<>();
        for (BalanceView b : ledgerService.listBalances(fundingId)) {
            if (filter != null && !filter.equals(b.assetCode())) {
                continue;
            }
            BigDecimal free = nz(b.available());
            BigDecimal locked = nz(b.frozen());
            BigDecimal withdrawing = withdrawingByCoin.getOrDefault(b.assetCode(), BigDecimal.ZERO);
            if (filter == null
                    && free.signum() == 0
                    && locked.signum() == 0
                    && withdrawing.signum() == 0) {
                continue;
            }
            out.add(fundingRow(b.assetCode(), free, locked, withdrawing, needBtcValuation, btcRates));
        }
        if (filter != null && out.isEmpty()) {
            BigDecimal withdrawing = withdrawingByCoin.getOrDefault(filter, BigDecimal.ZERO);
            out.add(fundingRow(filter, BigDecimal.ZERO, BigDecimal.ZERO, withdrawing, needBtcValuation, btcRates));
        } else if (filter == null) {
            for (Map.Entry<String, BigDecimal> e : withdrawingByCoin.entrySet()) {
                if (e.getValue() == null || e.getValue().signum() == 0) {
                    continue;
                }
                boolean seen = false;
                for (Map<String, Object> row : out) {
                    if (e.getKey().equals(row.get("asset"))) {
                        seen = true;
                        break;
                    }
                }
                if (!seen) {
                    out.add(
                            fundingRow(
                                    e.getKey(),
                                    BigDecimal.ZERO,
                                    BigDecimal.ZERO,
                                    e.getValue(),
                                    needBtcValuation,
                                    btcRates));
                }
            }
        }
        return out;
    }

    private static Map<String, Object> fundingRow(
            String asset,
            BigDecimal free,
            BigDecimal locked,
            BigDecimal withdrawing,
            boolean needBtcValuation,
            Map<String, BigDecimal> btcRates) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("asset", asset);
        row.put("free", plain(free));
        row.put("locked", plain(locked));
        row.put("freeze", "0");
        row.put("withdrawing", plain(nz(withdrawing)));
        // Binance schema always includes btcValuation; compute when requested else "0".
        if (needBtcValuation) {
            BigDecimal rate = btcRates.getOrDefault(asset, BigDecimal.ZERO);
            BigDecimal valuation = free.add(locked).multiply(rate).setScale(8, RoundingMode.HALF_UP);
            row.put("btcValuation", plain(valuation));
        } else {
            row.put("btcValuation", "0");
        }
        return row;
    }

    private UUID requireAccount(UUID userId, String accountType) {
        UUID id = findAccount(userId, accountType);
        if (id == null) {
            throw new BusinessException(
                    "ACCOUNT_MISSING", accountType + " account missing", HttpStatus.NOT_FOUND);
        }
        return id;
    }

    private UUID findAccount(UUID userId, String accountType) {
        return jdbc.query(
                """
                SELECT id FROM accounts
                WHERE user_id = ? AND account_type = ? AND mode = 'LOCAL' AND status = 'ACTIVE'
                """,
                rs -> rs.next() ? (UUID) rs.getObject(1) : null,
                userId,
                accountType);
    }

    private Map<String, Object> loadByIdempotency(String key) {
        return jdbc.query(
                "SELECT id FROM asset_transfers WHERE idempotency_key = ?",
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", rs.getLong("id"));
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

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private static String plain(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString();
    }
}
