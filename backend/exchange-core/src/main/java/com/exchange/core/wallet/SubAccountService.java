package com.exchange.core.wallet;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.LedgerModels.BalanceView;
import com.exchange.core.ledger.LedgerModels.LedgerTxResult;
import com.exchange.core.ledger.service.LedgerService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Binance Spot sub-account slice (LOCAL): virtualSubAccount + deposit subAddress / subHisrec
 * + list / spotSummary.
 *
 * <p>Futures/margin sub-account APIs remain out of scope. Virtual subs cannot login.
 */
@Service
public class SubAccountService {

    private static final String VIRTUAL_EMAIL_SUFFIX = "_virtual@local-sub.invalid";
    private static final String DISABLED_PASSWORD_HASH = "{disabled}VIRTUAL_SUB_NO_LOGIN";
    private static final Pattern SUB_STRING = Pattern.compile("^[A-Za-z0-9_]{3,32}$");

    private final JdbcTemplate jdbc;
    private final CapitalConfigService capitalConfigService;
    private final CapitalHistoryService capitalHistoryService;
    private final LedgerService ledgerService;
    private final AssetWalletService assetWalletService;

    public SubAccountService(
            JdbcTemplate jdbc,
            CapitalConfigService capitalConfigService,
            CapitalHistoryService capitalHistoryService,
            LedgerService ledgerService,
            AssetWalletService assetWalletService) {
        this.jdbc = jdbc;
        this.capitalConfigService = capitalConfigService;
        this.capitalHistoryService = capitalHistoryService;
        this.ledgerService = ledgerService;
        this.assetWalletService = assetWalletService;
    }

    /**
     * Binance Spot {@code POST /sapi/v1/sub-account/virtualSubAccount}.
     * Returns created virtual email.
     */
    @Transactional
    public Map<String, Object> createVirtual(UUID masterUserId, String subAccountString) {
        requireMasterSpot(masterUserId);
        if (subAccountString == null || subAccountString.isBlank()) {
            throw new BusinessException(
                    "SUB_ACCOUNT_REQUIRED", "subAccountString is required", HttpStatus.BAD_REQUEST);
        }
        String raw = subAccountString.trim();
        if (!SUB_STRING.matcher(raw).matches()) {
            throw new BusinessException(
                    "INVALID_SUB_ACCOUNT",
                    "subAccountString must be 3-32 chars [A-Za-z0-9_]",
                    HttpStatus.BAD_REQUEST);
        }
        String email = raw.toLowerCase(Locale.ROOT) + VIRTUAL_EMAIL_SUFFIX;
        Map<String, Object> existing = findByMasterEmail(masterUserId, email);
        if (existing != null) {
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("email", email);
            out.put("reused", true);
            return out;
        }

        UUID subUserId = UUID.randomUUID();
        UUID spotAccountId = UUID.randomUUID();
        UUID linkId = UUID.randomUUID();
        try {
            jdbc.update(
                    """
                    INSERT INTO users (id, email, password_hash, display_name, status)
                    VALUES (?, ?, ?, ?, 'ACTIVE')
                    """,
                    subUserId,
                    email,
                    DISABLED_PASSWORD_HASH,
                    raw);
            jdbc.update(
                    """
                    INSERT INTO accounts (id, user_id, account_type, mode, status)
                    VALUES (?, ?, 'SPOT', 'LOCAL', 'ACTIVE')
                    """,
                    spotAccountId,
                    subUserId);
            jdbc.update(
                    """
                    INSERT INTO sub_accounts (id, master_user_id, sub_user_id, email, spot_account_id, status)
                    VALUES (?, ?, ?, ?, ?, 'ACTIVE')
                    """,
                    linkId,
                    masterUserId,
                    subUserId,
                    email,
                    spotAccountId);
        } catch (DuplicateKeyException ex) {
            Map<String, Object> raced = findByMasterEmail(masterUserId, email);
            if (raced != null) {
                Map<String, Object> out = new LinkedHashMap<>();
                out.put("email", email);
                out.put("reused", true);
                return out;
            }
            throw new BusinessException(
                    "SUB_ACCOUNT_EXISTS", "Virtual sub-account email already exists", HttpStatus.CONFLICT);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("email", email);
        return out;
    }

    /** Binance Spot {@code GET /sapi/v1/capital/deposit/subAddress}. */
    @Transactional
    public Map<String, Object> depositSubAddress(
            UUID masterUserId, String email, String coin, String network) {
        UUID accountId = requireSubSpotAccount(masterUserId, email);
        return capitalConfigService.depositAddress(accountId, coin, network, null);
    }

    /**
     * Binance Spot {@code GET /sapi/v1/capital/deposit/subHisrec}.
     * Status filter: 0 / 1 / 6 when provided.
     */
    public List<Map<String, Object>> depositSubHistory(
            UUID masterUserId,
            String email,
            String coin,
            Integer status,
            Long startTime,
            Long endTime,
            Integer limit,
            Integer offset) {
        UUID accountId = requireSubSpotAccount(masterUserId, email);
        if (status != null && status != 0 && status != 1 && status != 6) {
            throw new BusinessException(
                    "INVALID_STATUS", "status must be 0, 1 or 6", HttpStatus.BAD_REQUEST);
        }
        int lim = limit == null ? 50 : Math.min(200, Math.max(1, limit));
        int off = offset == null ? 0 : Math.max(0, offset);
        List<Map<String, Object>> rows =
                capitalHistoryService.depositHistory(
                        accountId, coin, status, startTime, endTime, off, lim, false, null);
        return rows.stream().map(this::projectSubHisrec).toList();
    }

    /**
     * Binance Spot {@code GET /sapi/v1/sub-account/list}.
     * {@code page} default 1; {@code limit} default 1 max 200.
     */
    public Map<String, Object> list(
            UUID masterUserId, String email, String isFreeze, Integer page, Integer limit) {
        requireMasterSpot(masterUserId);
        Boolean freezeFilter = parseFreeze(isFreeze);
        String emailNorm = (email == null || email.isBlank()) ? null : email.trim().toLowerCase(Locale.ROOT);
        int p = page == null || page < 1 ? 1 : page;
        int lim = limit == null ? 1 : Math.min(200, Math.max(1, limit));
        int offset = (p - 1) * lim;

        StringBuilder where = new StringBuilder("WHERE master_user_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(masterUserId);
        if (emailNorm != null) {
            where.append(" AND lower(email) = ?");
            args.add(emailNorm);
        }
        if (freezeFilter != null) {
            where.append(freezeFilter ? " AND status = 'DISABLED'" : " AND status = 'ACTIVE'");
        }

        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(lim);
        pageArgs.add(offset);
        List<Map<String, Object>> rows = jdbc.query(
                """
                SELECT email, status, created_at
                FROM sub_accounts
                """
                        + where
                        + " ORDER BY created_at DESC, email ASC LIMIT ? OFFSET ?",
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("email", rs.getString("email"));
                    m.put("isFreeze", "DISABLED".equals(rs.getString("status")));
                    OffsetDateTime created = rs.getObject("created_at", OffsetDateTime.class);
                    m.put("createTime", created.toInstant().toEpochMilli());
                    m.put("isManagedSubAccount", false);
                    m.put("isAssetManagementSubAccount", false);
                    return m;
                },
                pageArgs.toArray());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("subAccounts", rows);
        return out;
    }

    /**
     * Binance Spot {@code GET /sapi/v1/sub-account/spotSummary}.
     * BTC valuation uses dust_asset_rates (same as getUserAsset).
     */
    public Map<String, Object> spotSummary(
            UUID masterUserId, String email, Integer page, Integer size) {
        UUID masterSpotId = requireMasterSpotAccount(masterUserId);
        String emailNorm = (email == null || email.isBlank()) ? null : email.trim().toLowerCase(Locale.ROOT);
        int p = page == null || page < 1 ? 1 : page;
        int pageSize = size == null ? 10 : Math.min(20, Math.max(1, size));
        int offset = (p - 1) * pageSize;

        StringBuilder where = new StringBuilder("WHERE master_user_id = ? AND status = 'ACTIVE'");
        List<Object> args = new ArrayList<>();
        args.add(masterUserId);
        if (emailNorm != null) {
            where.append(" AND lower(email) = ?");
            args.add(emailNorm);
        }

        Integer total = jdbc.query(
                "SELECT COUNT(*) FROM sub_accounts " + where,
                rs -> rs.next() ? rs.getInt(1) : 0,
                args.toArray());

        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add(offset);
        List<Map<String, Object>> subs = jdbc.query(
                """
                SELECT email, spot_account_id
                FROM sub_accounts
                """
                        + where
                        + " ORDER BY created_at DESC, email ASC LIMIT ? OFFSET ?",
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("email", rs.getString("email"));
                    m.put("spotAccountId", (UUID) rs.getObject("spot_account_id"));
                    return m;
                },
                pageArgs.toArray());

        Map<String, BigDecimal> rates = assetWalletService.btcValuationRates();
        List<Map<String, Object>> list = new ArrayList<>();
        for (Map<String, Object> sub : subs) {
            UUID acct = (UUID) sub.get("spotAccountId");
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("email", sub.get("email"));
            row.put("totalAsset", plainBtc(totalAssetBtc(acct, rates)));
            list.add(row);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("totalCount", total == null ? 0 : total.longValue());
        out.put("masterAccountTotalAsset", plainBtc(totalAssetBtc(masterSpotId, rates)));
        out.put("spotSubUserAssetBtcVoList", list);
        return out;
    }

    /** LOCAL ops: simulate deposit into virtual sub Spot account. */
    @Transactional
    public Map<String, Object> opsDeposit(
            UUID masterUserId, String email, String asset, BigDecimal amount, String idempotencyKey) {
        UUID accountId = requireSubSpotAccount(masterUserId, email);
        if (asset == null || asset.isBlank()) {
            throw new BusinessException("ASSET_REQUIRED", "asset is required", HttpStatus.BAD_REQUEST);
        }
        if (amount == null || amount.signum() <= 0) {
            throw new BusinessException("INVALID_AMOUNT", "amount must be positive", HttpStatus.BAD_REQUEST);
        }
        String key = (idempotencyKey == null || idempotencyKey.isBlank())
                ? "sub-dep:" + accountId + ":" + UUID.randomUUID()
                : idempotencyKey.trim();
        LedgerTxResult tx = ledgerService.simulateDeposit(accountId, asset.trim().toUpperCase(), amount, key);
        // Ensure deposit address exists so hisrec can project address.
        capitalConfigService.depositAddress(accountId, asset, "LOCAL", null);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("txId", tx.txId().toString());
        out.put("reused", tx.reused());
        out.put("email", email.trim().toLowerCase(Locale.ROOT));
        out.put("asset", asset.trim().toUpperCase(Locale.ROOT));
        out.put("amount", amount.stripTrailingZeros().toPlainString());
        return out;
    }

    private Map<String, Object> projectSubHisrec(Map<String, Object> src) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("amount", src.get("amount"));
        m.put("coin", src.get("coin"));
        m.put("network", src.get("network"));
        m.put("status", src.get("status"));
        m.put("address", src.get("address"));
        m.put("addressTag", src.get("addressTag"));
        m.put("txId", src.get("txId"));
        m.put("insertTime", src.get("insertTime"));
        m.put("transferType", src.getOrDefault("transferType", 0));
        m.put("confirmTimes", src.getOrDefault("confirmTimes", "1/1"));
        return m;
    }

    private UUID requireSubSpotAccount(UUID masterUserId, String email) {
        if (email == null || email.isBlank()) {
            throw new BusinessException(
                    "EMAIL_REQUIRED", "email / subAccountEmail is required", HttpStatus.BAD_REQUEST);
        }
        String emailNorm = email.trim().toLowerCase(Locale.ROOT);
        UUID accountId = jdbc.query(
                """
                SELECT spot_account_id FROM sub_accounts
                WHERE master_user_id = ? AND lower(email) = ? AND status = 'ACTIVE'
                """,
                rs -> rs.next() ? (UUID) rs.getObject(1) : null,
                masterUserId,
                emailNorm);
        if (accountId == null) {
            throw new BusinessException(
                    "SUB_ACCOUNT_NOT_FOUND", "Virtual sub-account not found", HttpStatus.NOT_FOUND);
        }
        return accountId;
    }

    private Map<String, Object> findByMasterEmail(UUID masterUserId, String email) {
        return jdbc.query(
                """
                SELECT email, spot_account_id FROM sub_accounts
                WHERE master_user_id = ? AND email = ?
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("email", rs.getString("email"));
                    m.put("spotAccountId", (UUID) rs.getObject("spot_account_id"));
                    return m;
                },
                masterUserId,
                email);
    }

    private void requireMasterSpot(UUID userId) {
        requireMasterSpotAccount(userId);
    }

    private UUID requireMasterSpotAccount(UUID userId) {
        UUID accountId = jdbc.query(
                """
                SELECT id FROM accounts
                WHERE user_id = ? AND account_type = 'SPOT' AND mode = 'LOCAL' AND status = 'ACTIVE'
                LIMIT 1
                """,
                rs -> rs.next() ? (UUID) rs.getObject(1) : null,
                userId);
        if (accountId == null) {
            throw new BusinessException("ACCOUNT_MISSING", "Spot account missing", HttpStatus.NOT_FOUND);
        }
        return accountId;
    }

    private BigDecimal totalAssetBtc(UUID accountId, Map<String, BigDecimal> rates) {
        BigDecimal total = BigDecimal.ZERO;
        for (BalanceView b : ledgerService.listBalances(accountId)) {
            BigDecimal qty = nz(b.available()).add(nz(b.frozen()));
            if (qty.signum() == 0) {
                continue;
            }
            BigDecimal rate = rates.getOrDefault(b.assetCode(), BigDecimal.ZERO);
            total = total.add(qty.multiply(rate));
        }
        return total.setScale(8, RoundingMode.HALF_UP);
    }

    private static Boolean parseFreeze(String isFreeze) {
        if (isFreeze == null || isFreeze.isBlank()) {
            return null;
        }
        String v = isFreeze.trim().toLowerCase(Locale.ROOT);
        if ("true".equals(v)) {
            return true;
        }
        if ("false".equals(v)) {
            return false;
        }
        throw new BusinessException(
                "INVALID_IS_FREEZE", "isFreeze must be true or false", HttpStatus.BAD_REQUEST);
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private static String plainBtc(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString();
    }
}
