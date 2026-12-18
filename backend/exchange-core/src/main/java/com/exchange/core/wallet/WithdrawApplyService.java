package com.exchange.core.wallet;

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
 * <p>Status: 6 Completed (default), 7 Pending Top-Up (cancelable), 1 Cancelled.
 */
@Service
public class WithdrawApplyService {

    public static final int STATUS_CANCELLED = 1;
    public static final int STATUS_COMPLETED = 6;
    public static final int STATUS_PENDING_TOP_UP = 7;

    private final JdbcTemplate jdbc;
    private final LedgerService ledgerService;
    private final WithdrawAddressService withdrawAddressService;
    private final AssetTransferService assetTransferService;
    private final WithdrawQuotaService withdrawQuotaService;

    public WithdrawApplyService(
            JdbcTemplate jdbc,
            LedgerService ledgerService,
            WithdrawAddressService withdrawAddressService,
            AssetTransferService assetTransferService,
            WithdrawQuotaService withdrawQuotaService) {
        this.jdbc = jdbc;
        this.ledgerService = ledgerService;
        this.withdrawAddressService = withdrawAddressService;
        this.assetTransferService = assetTransferService;
        this.withdrawQuotaService = withdrawQuotaService;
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

        int status = pendingTopUp ? STATUS_PENDING_TOP_UP : STATUS_COMPLETED;
        LedgerTxResult tx = ledgerService.simulateWithdraw(debitAccountId, asset, amount, orderId);
        try {
            jdbc.update(
                    """
                    INSERT INTO capital_withdraw_applies (
                        ledger_tx_id, account_id, coin, address, address_tag, network,
                        withdraw_order_id, wallet_type, amount, status)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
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
                    status);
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
     * Binance Spot {@code POST /sapi/v1/capital/withdraw/cancel}: cancel status=7 only.
     * Credits back via DEPOSIT_SIM reversing entry (append-only).
     */
    @Transactional
    public Map<String, Object> cancel(UUID userId, String withdrawId) {
        if (withdrawId == null || withdrawId.isBlank()) {
            throw new BusinessException("ID_REQUIRED", "id is required", HttpStatus.BAD_REQUEST);
        }
        String id = withdrawId.trim().toLowerCase().replace("-", "");
        if (id.length() != 32) {
            throw new BusinessException("INVALID_ID", "id must be withdraw ledger uuid without dashes", HttpStatus.BAD_REQUEST);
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
        UUID ledgerTxId;
        try {
            ledgerTxId = UUID.fromString(uuidStr);
        } catch (IllegalArgumentException ex) {
            throw new BusinessException("INVALID_ID", "invalid withdraw id", HttpStatus.BAD_REQUEST);
        }

        Map<String, Object> row = jdbc.query(
                """
                SELECT wa.ledger_tx_id, wa.account_id, wa.coin, wa.amount, wa.status, wa.withdraw_order_id,
                       wa.cancel_ledger_tx_id, a.user_id
                FROM capital_withdraw_applies wa
                JOIN accounts a ON a.id = wa.account_id
                WHERE wa.ledger_tx_id = ?
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("ledgerTxId", (UUID) rs.getObject("ledger_tx_id"));
                    m.put("accountId", (UUID) rs.getObject("account_id"));
                    m.put("coin", rs.getString("coin"));
                    m.put("amount", rs.getBigDecimal("amount"));
                    m.put("status", rs.getInt("status"));
                    m.put("orderId", rs.getString("withdraw_order_id"));
                    m.put("cancelTx", rs.getObject("cancel_ledger_tx_id"));
                    m.put("userId", (UUID) rs.getObject("user_id"));
                    return m;
                },
                ledgerTxId);
        if (row == null) {
            throw new BusinessException("WITHDRAW_NOT_FOUND", "Withdraw not found", HttpStatus.NOT_FOUND);
        }
        if (!userId.equals(row.get("userId"))) {
            throw new BusinessException("WITHDRAW_FORBIDDEN", "Withdraw does not belong to user", HttpStatus.FORBIDDEN);
        }
        int status = ((Number) row.get("status")).intValue();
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
        BigDecimal amount = (BigDecimal) row.get("amount");
        if (amount == null || amount.signum() <= 0) {
            throw new BusinessException(
                    "WITHDRAW_AMOUNT_MISSING",
                    "Legacy withdraw missing amount; cannot cancel",
                    HttpStatus.CONFLICT);
        }
        String coin = (String) row.get("coin");
        UUID accountId = (UUID) row.get("accountId");
        String orderId = (String) row.get("orderId");
        String cancelKey = "wdcancel:" + orderId;
        LedgerTxResult credit = ledgerService.simulateDeposit(accountId, coin, amount, cancelKey);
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

    static String toBinanceId(UUID txId) {
        return txId.toString().replace("-", "");
    }
}
