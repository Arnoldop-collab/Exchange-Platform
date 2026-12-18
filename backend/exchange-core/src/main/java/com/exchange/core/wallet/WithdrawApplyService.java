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
 * Binance Spot {@code POST /sapi/v1/capital/withdraw/apply} (LOCAL).
 * Debits SPOT (walletType=0) or FUNDING (walletType=1); never signs or broadcasts on mainnet.
 */
@Service
public class WithdrawApplyService {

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
     * Whitelist is always bound to the user's SPOT account; debit wallet depends on {@code walletType}.
     *
     * @return Binance-shaped {@code {id}} where id is ledger tx UUID without dashes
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
            Integer walletType) {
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

        // Idempotent reuse by withdrawOrderId (keyed by debit wallet account)
        Map<String, Object> existing = jdbc.query(
                """
                SELECT ledger_tx_id FROM capital_withdraw_applies
                WHERE account_id = ? AND withdraw_order_id = ?
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("ledgerTxId", (UUID) rs.getObject(1));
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
            return out;
        }

        withdrawQuotaService.assertWithinQuota(userId, asset, amount);

        LedgerTxResult tx = ledgerService.simulateWithdraw(debitAccountId, asset, amount, orderId);
        try {
            jdbc.update(
                    """
                    INSERT INTO capital_withdraw_applies (
                        ledger_tx_id, account_id, coin, address, address_tag, network,
                        withdraw_order_id, wallet_type)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    tx.txId(),
                    debitAccountId,
                    asset,
                    address.trim(),
                    tag,
                    net,
                    orderId,
                    wallet);
        } catch (DuplicateKeyException ex) {
            Map<String, Object> again = jdbc.query(
                    """
                    SELECT ledger_tx_id FROM capital_withdraw_applies
                    WHERE account_id = ? AND withdraw_order_id = ?
                    """,
                    rs -> {
                        if (!rs.next()) {
                            return null;
                        }
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("ledgerTxId", (UUID) rs.getObject(1));
                        return m;
                    },
                    debitAccountId,
                    orderId);
            if (again != null) {
                Map<String, Object> out = new LinkedHashMap<>();
                out.put("id", toBinanceId((UUID) again.get("ledgerTxId")));
                out.put("reused", true);
                out.put("walletType", wallet);
                return out;
            }
            throw ex;
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", toBinanceId(tx.txId()));
        out.put("reused", tx.reused());
        out.put("walletType", wallet);
        return out;
    }

    static String toBinanceId(UUID txId) {
        return txId.toString().replace("-", "");
    }
}
