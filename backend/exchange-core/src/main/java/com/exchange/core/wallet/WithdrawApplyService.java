package com.exchange.core.wallet;

import com.exchange.core.account.FastWithdrawSwitchService;
import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.LedgerModels.LedgerTxResult;
import com.exchange.core.ledger.service.LedgerService;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Binance Spot {@code POST /sapi/v1/capital/withdraw/apply} + {@code /withdraw/cancel} (LOCAL).
 * Debits SPOT (walletType=0) or FUNDING (walletType=1); never signs or broadcasts on mainnet.
 *
 * <p>Status: 6 Completed (default), 7 Pending Top-Up (cancelable/rejectable), 1 Cancelled, 3 Rejected.
 */
@Service
public class WithdrawApplyService {

    public static final int STATUS_CANCELLED = 1;
    public static final int STATUS_REJECTED = 3;
    public static final int STATUS_COMPLETED = 6;
    public static final int STATUS_PENDING_TOP_UP = 7;

    private final JdbcTemplate jdbc;
    private final LedgerService ledgerService;
    private final WithdrawAddressService withdrawAddressService;
    private final AssetTransferService assetTransferService;
    private final WithdrawQuotaService withdrawQuotaService;
    private final FastWithdrawSwitchService fastWithdrawSwitchService;
    private final CapitalConfigService capitalConfigService;

    public WithdrawApplyService(
            JdbcTemplate jdbc,
            LedgerService ledgerService,
            WithdrawAddressService withdrawAddressService,
            AssetTransferService assetTransferService,
            WithdrawQuotaService withdrawQuotaService,
            FastWithdrawSwitchService fastWithdrawSwitchService,
            CapitalConfigService capitalConfigService) {
        this.jdbc = jdbc;
        this.ledgerService = ledgerService;
        this.withdrawAddressService = withdrawAddressService;
        this.assetTransferService = assetTransferService;
        this.withdrawQuotaService = withdrawQuotaService;
        this.fastWithdrawSwitchService = fastWithdrawSwitchService;
        this.capitalConfigService = capitalConfigService;
    }

    /**
     * Apply LOCAL withdraw.
     *
     * @param pendingTopUp when true, status=7 (Pending Top-Up, cancelable); else status=6 Completed
     */
    @Transactional
    public Map<String, Object> apply(
            UUID userId,
            UUID spotAccountId,
            String coin,
            String address,
            BigDecimal amount,
            String network,
            String addressTag,
            String withdrawOrderId,
            Integer walletType,
            boolean pendingTopUp) {
        if (coin == null || coin.isBlank()) {
            throw new BusinessException("COIN_REQUIRED", "coin is required", HttpStatus.BAD_REQUEST);
        }
        if (address == null || address.isBlank()) {
            throw new BusinessException("ADDRESS_REQUIRED", "address is required", HttpStatus.BAD_REQUEST);
        }
        if (amount == null || amount.signum() <= 0) {
            throw new BusinessException("INVALID_AMOUNT", "amount must be positive", HttpStatus.BAD_REQUEST);
        }
        String asset = coin.trim().toUpperCase();
        capitalConfigService.assertWithdrawAmount(asset, amount);
        capitalConfigService.assertAddressTag(asset, addressTag);
        capitalConfigService.assertAddressFormat(asset, address, addressTag);
        String net = (network == null || network.isBlank())
                ? WithdrawAddressService.NETWORK_LOCAL
                : network.trim().toUpperCase();
        if (!WithdrawAddressService.NETWORK_LOCAL.equals(net)) {
            throw new BusinessException(
                    "UNSUPPORTED_NETWORK",
                    "Only LOCAL network is available (mainnet withdraw disabled)",
                    HttpStatus.BAD_REQUEST);
        }
        int wallet = walletType == null ? 0 : walletType;
        if (wallet != 0 && wallet != 1) {
            throw new BusinessException(
                    "WALLET_UNSUPPORTED",
                    "walletType must be 0 (SPOT) or 1 (FUNDING)",
                    HttpStatus.BAD_REQUEST);
        }

        UUID debitAccountId = wallet == 0 ? spotAccountId : assetTransferService.ensureFundingAccount(userId);

        if (!withdrawAddressService.hasWhitelist(spotAccountId, asset)) {
            throw new BusinessException(
                    "WHITELIST_REQUIRED",
                    "Configure a LOCAL withdraw whitelist address before apply",
                    HttpStatus.BAD_REQUEST);
        }
        String tag = addressTag == null ? "" : addressTag.trim();
        withdrawAddressService.assertWithdrawAllowed(spotAccountId, asset, address, net, tag);

        String orderId = (withdrawOrderId == null || withdrawOrderId.isBlank())
                ? "wdapply:" + UUID.randomUUID()
                : withdrawOrderId.trim();
        if (orderId.length() > 128) {
            throw new BusinessException("INVALID_ORDER_ID", "withdrawOrderId too long", HttpStatus.BAD_REQUEST);
        }

        Map<String, Object> existing = jdbc.query(
                """
                SELECT ledger_tx_id, status FROM capital_withdraw_applies
                WHERE account_id = ? AND withdraw_order_id = ?
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("ledgerTxId", (UUID) rs.getObject("ledger_tx_id"));
                    m.put("status", rs.getInt("status"));
                    return m;
                },
                debitAccountId,
                orderId);
        if (existing != null) {
            UUID txId = (UUID) existing.get("ledgerTxId");
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("id", toBinanceId(txId));
            out.put("reused", true);
            out.put("walletType", wallet);
            out.put("status", existing.get("status"));
            return out;
        }

        withdrawQuotaService.assertWithinQuota(userId, asset, amount);

        boolean fastWithdraw = fastWithdrawSwitchService.isEnabled(userId);
        if (fastWithdraw) {
            BigDecimal internalMin = capitalConfigService.withdrawInternalMin(asset);
            if (amount.compareTo(internalMin) < 0) {
                throw new BusinessException(
                        "WITHDRAW_INTERNAL_MIN",
                        "Fast Withdraw amount below withdrawInternalMin (" + plain(internalMin) + ")",
                        HttpStatus.BAD_REQUEST);
            }
        }
        int status = pendingTopUp ? STATUS_PENDING_TOP_UP : STATUS_COMPLETED;
        LedgerTxResult tx = ledgerService.simulateWithdraw(debitAccountId, asset, amount, orderId);
        try {
            jdbc.update(
                    """
                    INSERT INTO capital_withdraw_applies (
                        ledger_tx_id, account_id, coin, address, address_tag, network,
                        withdraw_order_id, wallet_type, amount, status, fast_withdraw)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    tx.txId(),
                    debitAccountId,
                    asset,
                    address.trim(),
                    tag,
                    net,
                    orderId,
                    wallet,
                    amount,
                    status,
                    fastWithdraw);
        } catch (DuplicateKeyException ex) {
            Map<String, Object> again = jdbc.query(
                    """
                    SELECT ledger_tx_id, status FROM capital_withdraw_applies
                    WHERE account_id = ? AND withdraw_order_id = ?
                    """,
                    rs -> {
                        if (!rs.next()) {
                            return null;
                        }
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("ledgerTxId", (UUID) rs.getObject("ledger_tx_id"));
                        m.put("status", rs.getInt("status"));
                        return m;
                    },
                    debitAccountId,
                    orderId);
            if (again != null) {
                Map<String, Object> out = new LinkedHashMap<>();
                out.put("id", toBinanceId((UUID) again.get("ledgerTxId")));
                out.put("reused", true);
                out.put("walletType", wallet);
                out.put("status", again.get("status"));
                return out;
            }
            throw ex;
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", toBinanceId(tx.txId()));
        out.put("reused", tx.reused());
        out.put("walletType", wallet);
        out.put("status", status);
        out.put("fastWithdraw", fastWithdraw);
        out.put("transferType", fastWithdraw ? 1 : 0);
        return out;
    }

    /** Backward-compatible apply (Completed). */
    @Transactional
    public Map<String, Object> apply(
            UUID userId,
            UUID spotAccountId,
            String coin,
            String address,
            BigDecimal amount,
            String network,
            String addressTag,
            String withdrawOrderId,
            Integer walletType) {
        return apply(
                userId,
                spotAccountId,
                coin,
                address,
                amount,
                network,
                addressTag,
                withdrawOrderId,
                walletType,
                false);
    }

    /**
     * LOCAL ops: complete a Pending Top-Up withdraw (status 7 → 6). No ledger movement.
     */
    @Transactional
    public Map<String, Object> complete(UUID userId, String withdrawId) {
        ApplyRow row = loadOwnedApply(userId, withdrawId);
        int status = row.status();
        if (status == STATUS_COMPLETED) {
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("success", true);
            out.put("reused", true);
            out.put("id", toBinanceId(row.ledgerTxId()));
            out.put("status", STATUS_COMPLETED);
            return out;
        }
        if (status != STATUS_PENDING_TOP_UP) {
            throw new BusinessException(
                    "WITHDRAW_NOT_COMPLETABLE",
                    "Only status 7 (Pending Top-Up) can be completed",
                    HttpStatus.BAD_REQUEST);
        }
        int n = jdbc.update(
                """
                UPDATE capital_withdraw_applies
                SET status = ?
                WHERE ledger_tx_id = ? AND status = ?
                """,
                STATUS_COMPLETED,
                row.ledgerTxId(),
                STATUS_PENDING_TOP_UP);
        if (n < 1) {
            throw new BusinessException("WITHDRAW_CONFLICT", "Withdraw status changed", HttpStatus.CONFLICT);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("success", true);
        out.put("id", toBinanceId(row.ledgerTxId()));
        out.put("status", STATUS_COMPLETED);
        return out;
    }

    /**
     * Binance Spot {@code POST /sapi/v1/capital/withdraw/cancel}: cancel status=7 only.
     * Credits back via DEPOSIT_SIM reversing entry (append-only).
     */
    @Transactional
    public Map<String, Object> cancel(UUID userId, String withdrawId) {
        ApplyRow row = loadOwnedApply(userId, withdrawId);
        UUID ledgerTxId = row.ledgerTxId();
        int status = row.status();
        if (status == STATUS_CANCELLED) {
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("success", true);
            out.put("reused", true);
            out.put("id", toBinanceId(ledgerTxId));
            out.put("status", STATUS_CANCELLED);
            return out;
        }
        if (status != STATUS_PENDING_TOP_UP) {
            throw new BusinessException(
                    "WITHDRAW_NOT_CANCELABLE",
                    "Only status 7 (Pending Top-Up) can be cancelled",
                    HttpStatus.BAD_REQUEST);
        }
        BigDecimal amount = row.amount();
        if (amount == null || amount.signum() <= 0) {
            throw new BusinessException(
                    "WITHDRAW_AMOUNT_MISSING",
                    "Legacy withdraw missing amount; cannot cancel",
                    HttpStatus.CONFLICT);
        }
        String cancelKey = "wdcancel:" + row.orderId();
        LedgerTxResult credit =
                ledgerService.simulateDeposit(row.accountId(), row.coin(), amount, cancelKey);
        jdbc.update(
                """
                UPDATE capital_withdraw_applies
                SET status = ?, cancel_ledger_tx_id = ?
                WHERE ledger_tx_id = ? AND status = ?
                """,
                STATUS_CANCELLED,
                credit.txId(),
                ledgerTxId,
                STATUS_PENDING_TOP_UP);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("success", true);
        out.put("id", toBinanceId(ledgerTxId));
        out.put("status", STATUS_CANCELLED);
        out.put("reused", credit.reused());
        return out;
    }

    /**
     * LOCAL ops: reject Pending Top-Up (status 7 → 3). Credits back via reversing DEPOSIT_SIM
     * (same fund path as cancel; Binance may reject status 7 after review).
     */
    @Transactional
    public Map<String, Object> reject(UUID userId, String withdrawId) {
        ApplyRow row = loadOwnedApply(userId, withdrawId);
        UUID ledgerTxId = row.ledgerTxId();
        int status = row.status();
        if (status == STATUS_REJECTED) {
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("success", true);
            out.put("reused", true);
            out.put("id", toBinanceId(ledgerTxId));
            out.put("status", STATUS_REJECTED);
            return out;
        }
        if (status != STATUS_PENDING_TOP_UP) {
            throw new BusinessException(
                    "WITHDRAW_NOT_REJECTABLE",
                    "Only status 7 (Pending Top-Up) can be rejected",
                    HttpStatus.BAD_REQUEST);
        }
        BigDecimal amount = row.amount();
        if (amount == null || amount.signum() <= 0) {
            throw new BusinessException(
                    "WITHDRAW_AMOUNT_MISSING",
                    "Legacy withdraw missing amount; cannot reject",
                    HttpStatus.CONFLICT);
        }
        String rejectKey = "wdreject:" + row.orderId();
        LedgerTxResult credit =
                ledgerService.simulateDeposit(row.accountId(), row.coin(), amount, rejectKey);
        int n = jdbc.update(
                """
                UPDATE capital_withdraw_applies
                SET status = ?, cancel_ledger_tx_id = ?
                WHERE ledger_tx_id = ? AND status = ?
                """,
                STATUS_REJECTED,
                credit.txId(),
                ledgerTxId,
                STATUS_PENDING_TOP_UP);
        if (n < 1) {
            throw new BusinessException("WITHDRAW_CONFLICT", "Withdraw status changed", HttpStatus.CONFLICT);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("success", true);
        out.put("id", toBinanceId(ledgerTxId));
        out.put("status", STATUS_REJECTED);
        out.put("reused", credit.reused());
        return out;
    }

    private ApplyRow loadOwnedApply(UUID userId, String withdrawId) {
        if (withdrawId == null || withdrawId.isBlank()) {
            throw new BusinessException("ID_REQUIRED", "id is required", HttpStatus.BAD_REQUEST);
        }
        UUID ledgerTxId = parseBinanceId(withdrawId);
        ApplyRow row = jdbc.query(
                """
                SELECT wa.ledger_tx_id, wa.account_id, wa.coin, wa.amount, wa.status, wa.withdraw_order_id,
                       a.user_id
                FROM capital_withdraw_applies wa
                JOIN accounts a ON a.id = wa.account_id
                WHERE wa.ledger_tx_id = ?
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    return new ApplyRow(
                            (UUID) rs.getObject("ledger_tx_id"),
                            (UUID) rs.getObject("account_id"),
                            rs.getString("coin"),
                            rs.getBigDecimal("amount"),
                            rs.getInt("status"),
                            rs.getString("withdraw_order_id"),
                            (UUID) rs.getObject("user_id"));
                },
                ledgerTxId);
        if (row == null) {
            throw new BusinessException("WITHDRAW_NOT_FOUND", "Withdraw not found", HttpStatus.NOT_FOUND);
        }
        if (!userId.equals(row.userId())) {
            throw new BusinessException(
                    "WITHDRAW_FORBIDDEN", "Withdraw does not belong to user", HttpStatus.FORBIDDEN);
        }
        return row;
    }

    static UUID parseBinanceId(String withdrawId) {
        String id = withdrawId.trim().toLowerCase().replace("-", "");
        if (id.length() != 32) {
            throw new BusinessException(
                    "INVALID_ID", "id must be withdraw ledger uuid without dashes", HttpStatus.BAD_REQUEST);
        }
        String uuidStr = id.substring(0, 8)
                + "-"
                + id.substring(8, 12)
                + "-"
                + id.substring(12, 16)
                + "-"
                + id.substring(16, 20)
                + "-"
                + id.substring(20);
        try {
            return UUID.fromString(uuidStr);
        } catch (IllegalArgumentException ex) {
            throw new BusinessException("INVALID_ID", "invalid withdraw id", HttpStatus.BAD_REQUEST);
        }
    }

    static String toBinanceId(UUID txId) {
        return txId.toString().replace("-", "");
    }

    private static String plain(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString();
    }

    private record ApplyRow(
            UUID ledgerTxId,
            UUID accountId,
            String coin,
            BigDecimal amount,
            int status,
            String orderId,
            UUID userId) {}
}
