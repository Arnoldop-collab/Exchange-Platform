package com.exchange.core.wallet;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.LedgerModels.BalanceView;
import com.exchange.core.ledger.LedgerModels.LedgerTxResult;
import com.exchange.core.ledger.Money;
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
 * + list / spotSummary / status / assets + Spot universalTransfer / transfer history.
 *
 * <p>Futures/margin sub-account APIs remain out of scope. Virtual subs cannot login.
 */
@Service
public class SubAccountService {

    private static final String VIRTUAL_EMAIL_SUFFIX = "_virtual@local-sub.invalid";
    private static final String DISABLED_PASSWORD_HASH = "{disabled}VIRTUAL_SUB_NO_LOGIN";
    private static final Pattern SUB_STRING = Pattern.compile("^[A-Za-z0-9_]{3,32}$");
    private static final long TRANSFER_MAX_WINDOW_MS = 30L * 24 * 60 * 60 * 1000;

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
     * Binance Spot {@code GET /sapi/v1/sub-account/status}.
     * LOCAL: margin/futures always false; freeze maps to isSubUserEnabled=false.
     */
    public List<Map<String, Object>> status(UUID masterUserId, String email) {
        requireMasterSpot(masterUserId);
        String emailNorm = (email == null || email.isBlank()) ? null : email.trim().toLowerCase(Locale.ROOT);
        StringBuilder where = new StringBuilder("WHERE master_user_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(masterUserId);
        if (emailNorm != null) {
            where.append(" AND lower(email) = ?");
            args.add(emailNorm);
        }
        return jdbc.query(
                """
                SELECT email, status, created_at
                FROM sub_accounts
                """
                        + where
                        + " ORDER BY created_at DESC, email ASC",
                (rs, i) -> {
                    boolean active = "ACTIVE".equals(rs.getString("status"));
                    OffsetDateTime created = rs.getObject("created_at", OffsetDateTime.class);
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("email", rs.getString("email"));
                    m.put("isSubUserEnabled", active);
                    m.put("isUserActive", active);
                    m.put("insertTime", created.toInstant().toEpochMilli());
                    m.put("isMarginEnabled", false);
                    m.put("isFutureEnabled", false);
                    m.put("mobile", 0L);
                    return m;
                },
                args.toArray());
    }

    /**
     * Binance Spot {@code GET /sapi/v3/sub-account/assets} (numeric) and
     * {@code GET /sapi/v4/sub-account/assets} (string amounts).
     *
     * <p>Frozen ({@code DISABLED}) subs remain queryable for master visibility.
     */
    public Map<String, Object> assets(UUID masterUserId, String email, boolean stringAmounts) {
        requireMasterSpot(masterUserId);
        UUID accountId = requireSubSpotAccountAnyStatus(masterUserId, email);
        Map<String, BigDecimal> withdrawingByCoin =
                capitalConfigService.pendingWithdrawingByCoin(accountId);
        List<Map<String, Object>> balances = new ArrayList<>();
        for (BalanceView b : ledgerService.listBalances(accountId)) {
            BigDecimal free = nz(b.available());
            BigDecimal locked = nz(b.frozen());
            BigDecimal withdrawing = withdrawingByCoin.getOrDefault(b.assetCode(), BigDecimal.ZERO);
            if (free.signum() == 0 && locked.signum() == 0 && withdrawing.signum() == 0) {
                continue;
            }
            balances.add(assetRow(b.assetCode(), free, locked, withdrawing, stringAmounts));
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("balances", balances);
        return out;
    }

    /**
     * LOCAL ops: freeze/unfreeze virtual sub-account ({@code DISABLED}/{@code ACTIVE}).
     * Frozen subs cannot receive universalTransfer or deposit ops.
     */
    @Transactional
    public Map<String, Object> setFreeze(UUID masterUserId, String email, Boolean freeze) {
        requireMasterSpot(masterUserId);
        if (email == null || email.isBlank()) {
            throw new BusinessException("EMAIL_REQUIRED", "email is required", HttpStatus.BAD_REQUEST);
        }
        if (freeze == null) {
            throw new BusinessException("FREEZE_REQUIRED", "freeze is required", HttpStatus.BAD_REQUEST);
        }
        String emailNorm = email.trim().toLowerCase(Locale.ROOT);
        String status = freeze ? "DISABLED" : "ACTIVE";
        int n = jdbc.update(
                """
                UPDATE sub_accounts
                SET status = ?
                WHERE master_user_id = ? AND lower(email) = ?
                """,
                status,
                masterUserId,
                emailNorm);
        if (n < 1) {
            throw new BusinessException(
                    "SUB_ACCOUNT_NOT_FOUND", "Virtual sub-account not found", HttpStatus.NOT_FOUND);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("email", emailNorm);
        out.put("isFreeze", freeze);
        out.put("status", status);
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

    /**
     * Binance Spot {@code POST /sapi/v1/sub-account/universalTransfer} (LOCAL SPOT↔SPOT only).
     * Blank from/to email defaults to master email.
     */
    @Transactional
    public Map<String, Object> universalTransfer(
            UUID masterUserId,
            String fromEmail,
            String toEmail,
            String fromAccountType,
            String toAccountType,
            String asset,
            BigDecimal amount,
            String clientTranId) {
        assertSpotOnly(fromAccountType, toAccountType);
        if (asset == null || asset.isBlank()) {
            throw new BusinessException("ASSET_REQUIRED", "asset is required", HttpStatus.BAD_REQUEST);
        }
        if (amount == null || amount.signum() <= 0) {
            throw new BusinessException("INVALID_AMOUNT", "amount must be positive", HttpStatus.BAD_REQUEST);
        }
        String masterEmail = masterEmail(masterUserId);
        String from = resolvePartyEmail(masterUserId, masterEmail, fromEmail);
        String to = resolvePartyEmail(masterUserId, masterEmail, toEmail);
        if (from.equals(to)) {
            throw new BusinessException(
                    "INVALID_TRANSFER", "fromEmail and toEmail must differ", HttpStatus.BAD_REQUEST);
        }
        String assetCode = asset.trim().toUpperCase(Locale.ROOT);
        String clientId = (clientTranId == null || clientTranId.isBlank())
                ? "subut:" + UUID.randomUUID().toString().replace("-", "")
                : clientTranId.trim();
        if (clientId.length() > 128) {
            throw new BusinessException("INVALID_CLIENT_TRAN_ID", "clientTranId too long", HttpStatus.BAD_REQUEST);
        }

        Map<String, Object> existing = loadTransferByClient(masterUserId, clientId);
        if (existing != null) {
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("tranId", existing.get("tranId"));
            out.put("clientTranId", clientId);
            out.put("reused", true);
            return out;
        }

        UUID fromAccount = resolveSpotAccount(masterUserId, masterEmail, from);
        UUID toAccount = resolveSpotAccount(masterUserId, masterEmail, to);
        int scale = scaleOf(assetCode);
        BigDecimal qty = Money.normalize(amount, scale);
        String idem = "sub-ut:" + masterUserId + ":" + clientId;
        LedgerTxResult tx = ledgerService.walletTransfer(
                fromAccount, toAccount, assetCode, qty, "SUB_UNIVERSAL", clientId, idem);

        long now = System.currentTimeMillis();
        Long tranId;
        try {
            tranId = jdbc.query(
                    """
                    INSERT INTO sub_account_transfers (
                        master_user_id, from_email, to_email, asset_code, amount,
                        from_account_type, to_account_type, status, client_tran_id,
                        ledger_tx_id, create_time_ms)
                    VALUES (?, ?, ?, ?, ?, 'SPOT', 'SPOT', 'SUCCESS', ?, ?, ?)
                    RETURNING id
                    """,
                    rs -> rs.next() ? rs.getLong(1) : null,
                    masterUserId,
                    from,
                    to,
                    assetCode,
                    qty,
                    clientId,
                    tx.txId(),
                    now);
        } catch (DuplicateKeyException ex) {
            Map<String, Object> raced = loadTransferByClient(masterUserId, clientId);
            if (raced != null) {
                Map<String, Object> out = new LinkedHashMap<>();
                out.put("tranId", raced.get("tranId"));
                out.put("clientTranId", clientId);
                out.put("reused", true);
                return out;
            }
            throw ex;
        }
        if (tranId == null) {
            throw new IllegalStateException("Failed to persist sub-account transfer");
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("tranId", tranId);
        out.put("clientTranId", clientId);
        return out;
    }

    /**
     * Binance Spot {@code GET /sapi/v1/sub-account/sub/transfer/history}.
     * fromEmail and toEmail cannot both be set; default fromEmail = master.
     */
    public List<Map<String, Object>> transferHistory(
            UUID masterUserId,
            String fromEmail,
            String toEmail,
            Long startTime,
            Long endTime,
            Integer page,
            Integer limit) {
        String masterEmail = masterEmail(masterUserId);
        boolean hasFrom = fromEmail != null && !fromEmail.isBlank();
        boolean hasTo = toEmail != null && !toEmail.isBlank();
        if (hasFrom && hasTo) {
            throw new BusinessException(
                    "INVALID_EMAIL_FILTER",
                    "fromEmail and toEmail cannot be sent at the same time",
                    HttpStatus.BAD_REQUEST);
        }
        long end = endTime == null ? System.currentTimeMillis() : endTime;
        long start = startTime == null ? end - TRANSFER_MAX_WINDOW_MS : startTime;
        if (start > end) {
            throw new BusinessException(
                    "INVALID_TIME", "startTime must be <= endTime", HttpStatus.BAD_REQUEST);
        }
        if (end - start > TRANSFER_MAX_WINDOW_MS) {
            throw new BusinessException(
                    "INVALID_TIME_RANGE", "time range must be <= 30 days", HttpStatus.BAD_REQUEST);
        }
        int p = page == null || page < 1 ? 1 : page;
        int lim = limit == null ? 1 : Math.min(200, Math.max(1, limit));
        int offset = (p - 1) * lim;

        StringBuilder where = new StringBuilder(
                """
                WHERE master_user_id = ?
                  AND create_time_ms >= ?
                  AND create_time_ms <= ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(masterUserId);
        args.add(start);
        args.add(end);
        if (hasTo) {
            where.append(" AND lower(to_email) = ?");
            args.add(toEmail.trim().toLowerCase(Locale.ROOT));
        } else {
            String from = hasFrom ? fromEmail.trim().toLowerCase(Locale.ROOT) : masterEmail;
            where.append(" AND lower(from_email) = ?");
            args.add(from);
        }
        args.add(lim);
        args.add(offset);

        return jdbc.query(
                """
                SELECT id, from_email, to_email, asset_code, amount, status, create_time_ms
                FROM sub_account_transfers
                """
                        + where
                        + " ORDER BY create_time_ms DESC, id DESC LIMIT ? OFFSET ?",
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("from", rs.getString("from_email"));
                    m.put("to", rs.getString("to_email"));
                    m.put("asset", rs.getString("asset_code"));
                    m.put("qty", rs.getBigDecimal("amount").stripTrailingZeros().toPlainString());
                    m.put("status", rs.getString("status"));
                    m.put("tranId", rs.getLong("id"));
                    m.put("time", rs.getLong("create_time_ms"));
                    return m;
                },
                args.toArray());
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

    /** Assets query allows DISABLED (frozen) subs so master can still inspect balances. */
    private UUID requireSubSpotAccountAnyStatus(UUID masterUserId, String email) {
        if (email == null || email.isBlank()) {
            throw new BusinessException(
                    "EMAIL_REQUIRED", "email is required", HttpStatus.BAD_REQUEST);
        }
        String emailNorm = email.trim().toLowerCase(Locale.ROOT);
        UUID accountId = jdbc.query(
                """
                SELECT spot_account_id FROM sub_accounts
                WHERE master_user_id = ? AND lower(email) = ?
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

    private static Map<String, Object> assetRow(
            String asset, BigDecimal free, BigDecimal locked, BigDecimal withdrawing, boolean asString) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("asset", asset);
        if (asString) {
            row.put("free", plainBtc(nz(free)));
            row.put("locked", plainBtc(nz(locked)));
            row.put("freeze", "0");
            row.put("withdrawing", plainBtc(nz(withdrawing)));
        } else {
            row.put("free", free);
            row.put("locked", locked);
            row.put("freeze", BigDecimal.ZERO);
            row.put("withdrawing", withdrawing);
        }
        return row;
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

    private String masterEmail(UUID masterUserId) {
        requireMasterSpotAccount(masterUserId);
        String email = jdbc.query(
                "SELECT lower(email) FROM users WHERE id = ?",
                rs -> rs.next() ? rs.getString(1) : null,
                masterUserId);
        if (email == null || email.isBlank()) {
            throw new BusinessException("ACCOUNT_MISSING", "Master user missing", HttpStatus.NOT_FOUND);
        }
        return email;
    }

    private static void assertSpotOnly(String fromAccountType, String toAccountType) {
        if (fromAccountType == null
                || fromAccountType.isBlank()
                || toAccountType == null
                || toAccountType.isBlank()) {
            throw new BusinessException(
                    "ACCOUNT_TYPE_REQUIRED",
                    "fromAccountType and toAccountType are required",
                    HttpStatus.BAD_REQUEST);
        }
        String from = fromAccountType.trim().toUpperCase(Locale.ROOT);
        String to = toAccountType.trim().toUpperCase(Locale.ROOT);
        if (!"SPOT".equals(from) || !"SPOT".equals(to)) {
            throw new BusinessException(
                    "ACCOUNT_TYPE_UNSUPPORTED",
                    "LOCAL universalTransfer supports SPOT↔SPOT only",
                    HttpStatus.BAD_REQUEST);
        }
    }

    private String resolvePartyEmail(UUID masterUserId, String masterEmail, String emailOrBlank) {
        if (emailOrBlank == null || emailOrBlank.isBlank()) {
            return masterEmail;
        }
        String email = emailOrBlank.trim().toLowerCase(Locale.ROOT);
        if (masterEmail.equals(email)) {
            return masterEmail;
        }
        Integer ok = jdbc.query(
                """
                SELECT 1 FROM sub_accounts
                WHERE master_user_id = ? AND lower(email) = ? AND status = 'ACTIVE'
                """,
                rs -> rs.next() ? 1 : null,
                masterUserId,
                email);
        if (ok == null) {
            throw new BusinessException(
                    "SUB_ACCOUNT_NOT_FOUND", "Virtual sub-account not found: " + email, HttpStatus.NOT_FOUND);
        }
        return email;
    }

    private UUID resolveSpotAccount(UUID masterUserId, String masterEmail, String email) {
        if (masterEmail.equals(email)) {
            return requireMasterSpotAccount(masterUserId);
        }
        return requireSubSpotAccount(masterUserId, email);
    }

    private Map<String, Object> loadTransferByClient(UUID masterUserId, String clientTranId) {
        return jdbc.query(
                """
                SELECT id FROM sub_account_transfers
                WHERE master_user_id = ? AND client_tran_id = ?
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("tranId", rs.getLong("id"));
                    return m;
                },
                masterUserId,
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
