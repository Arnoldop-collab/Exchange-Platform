package com.exchange.core.wallet;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.LedgerModels.LedgerTxResult;
import com.exchange.core.ledger.service.LedgerService;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Binance Spot {@code POST /sapi/v1/capital/deposit/credit-apply} (LOCAL).
 *
 * <p>Credits arrivals in status 7 (Wrong Deposit) or 8 (Waiting User confirm) via DEPOSIT_SIM.
 * Does not enable mainnet chain monitoring.
 */
@Service
public class DepositCreditApplyService {

    /** Binance deposit hisrec status: 0 pending. */
    public static final int STATUS_PENDING = 0;
    public static final int STATUS_SUCCESS = 1;
    /** Binance: 2 rejected. */
    public static final int STATUS_REJECTED = 2;
    /** Binance: 6 credited but cannot withdraw. */
    public static final int STATUS_CREDITED_LOCKED = 6;
    public static final int STATUS_WRONG = 7;
    public static final int STATUS_WAITING_CONFIRM = 8;

    private final JdbcTemplate jdbc;
    private final LedgerService ledgerService;
    private final CapitalConfigService capitalConfigService;

    public DepositCreditApplyService(
            JdbcTemplate jdbc, LedgerService ledgerService, CapitalConfigService capitalConfigService) {
        this.jdbc = jdbc;
        this.ledgerService = ledgerService;
        this.capitalConfigService = capitalConfigService;
    }

    /**
     * LOCAL ops: seed a deposit arrival for hisrec drills (default status 8).
     * Allowed: 0 pending / 2 rejected / 6 credited-locked / 7 wrong / 8 waiting confirm.
     * Status 1 success is produced by credit-apply, not seed.
     */
    @Transactional
    public Map<String, Object> seedArrival(
            UUID userId,
            UUID accountId,
            String coin,
            BigDecimal amount,
            String txId,
            Integer status,
            String address,
            String addressTag) {
        if (coin == null || coin.isBlank()) {
            throw new BusinessException("COIN_REQUIRED", "coin is required", HttpStatus.BAD_REQUEST);
        }
        if (amount == null || amount.signum() <= 0) {
            throw new BusinessException("INVALID_AMOUNT", "amount must be positive", HttpStatus.BAD_REQUEST);
        }
        String asset = coin.trim().toUpperCase();
        capitalConfigService.assertDepositAllowed(asset);
        capitalConfigService.assertAboveDepositDust(asset, amount);
        int st = status == null ? STATUS_WAITING_CONFIRM : status;
        if (st != STATUS_PENDING
                && st != STATUS_REJECTED
                && st != STATUS_CREDITED_LOCKED
                && st != STATUS_WRONG
                && st != STATUS_WAITING_CONFIRM) {
            throw new BusinessException(
                    "INVALID_STATUS",
                    "seed status must be 0/2/6/7/8 (not 1 success)",
                    HttpStatus.BAD_REQUEST);
        }
        String tx = (txId == null || txId.isBlank())
                ? "arr:" + UUID.randomUUID().toString().replace("-", "")
                : txId.trim();
        if (tx.length() > 128) {
            throw new BusinessException("INVALID_TX_ID", "txId too long", HttpStatus.BAD_REQUEST);
        }
        long now = System.currentTimeMillis();
        String addr = address == null ? "" : address.trim();
        String tag = addressTag == null ? "" : addressTag.trim();

        Long id = jdbc.query(
                """
                INSERT INTO capital_deposit_arrivals (
                    account_id, user_id, coin, amount, network, address, address_tag,
                    tx_id, status, insert_time_ms)
                VALUES (?, ?, ?, ?, 'LOCAL', ?, ?, ?, ?, ?)
                ON CONFLICT (tx_id) DO NOTHING
                RETURNING id
                """,
                rs -> rs.next() ? rs.getLong(1) : null,
                accountId,
                userId,
                asset,
                amount,
                addr,
                tag,
                tx,
                st,
                now);
        if (id == null) {
            Map<String, Object> existing = loadByTx(accountId, tx);
            if (existing != null) {
                Map<String, Object> out = new LinkedHashMap<>(existing);
                out.put("reused", true);
                return out;
            }
            throw new BusinessException("ARRIVAL_CONFLICT", "Could not create deposit arrival", HttpStatus.CONFLICT);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("depositId", id);
        out.put("txId", tx);
        out.put("coin", asset);
        out.put("amount", amount.stripTrailingZeros().toPlainString());
        out.put("status", st);
        out.put("reused", false);
        return out;
    }

    /**
     * Apply one-click credit. Prefer {@code depositId}; else {@code txId}.
     * Response mirrors Binance {@code code/message/data/success}.
     */
    @Transactional
    public Map<String, Object> creditApply(UUID userId, UUID accountId, Long depositId, String txId) {
        if (depositId == null && (txId == null || txId.isBlank())) {
            throw new BusinessException(
                    "DEPOSIT_REQUIRED",
                    "depositId or txId is required",
                    HttpStatus.BAD_REQUEST);
        }
        Map<String, Object> row = depositId != null
                ? lockById(accountId, depositId)
                : lockByTx(accountId, txId.trim());
        int status = (Integer) row.get("status");
        Long id = (Long) row.get("id");
        if (status == STATUS_SUCCESS) {
            return binanceOk(true);
        }
        if (status != STATUS_WRONG && status != STATUS_WAITING_CONFIRM) {
            throw new BusinessException(
                    "DEPOSIT_NOT_CREDITABLE",
                    "Only status 7/8 deposits can be credited",
                    HttpStatus.BAD_REQUEST);
        }

        String asset = (String) row.get("coin");
        BigDecimal amount = (BigDecimal) row.get("amount");
        capitalConfigService.assertDepositAllowed(asset);
        capitalConfigService.assertAboveDepositDust(asset, amount);
        String idem = "depcredit:" + id;
        LedgerTxResult tx = ledgerService.simulateDeposit(accountId, asset, amount, idem);
        long now = System.currentTimeMillis();
        int n = jdbc.update(
                """
                UPDATE capital_deposit_arrivals
                SET status = ?, ledger_tx_id = ?, complete_time_ms = ?
                WHERE id = ? AND status IN (?, ?)
                """,
                STATUS_SUCCESS,
                tx.txId(),
                now,
                id,
                STATUS_WRONG,
                STATUS_WAITING_CONFIRM);
        if (n < 1) {
            throw new BusinessException("DEPOSIT_CONFLICT", "Deposit status changed", HttpStatus.CONFLICT);
        }
        return binanceOk(true);
    }

    private static Map<String, Object> binanceOk(boolean data) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("code", "000000");
        out.put("message", "success");
        out.put("data", data);
        out.put("success", true);
        return out;
    }

    private Map<String, Object> lockById(UUID accountId, Long depositId) {
        Map<String, Object> row = jdbc.query(
                """
                SELECT id, coin, amount, status, tx_id
                FROM capital_deposit_arrivals
                WHERE id = ? AND account_id = ?
                FOR UPDATE
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", rs.getLong("id"));
                    m.put("coin", rs.getString("coin"));
                    m.put("amount", rs.getBigDecimal("amount"));
                    m.put("status", (int) rs.getShort("status"));
                    m.put("txId", rs.getString("tx_id"));
                    return m;
                },
                depositId,
                accountId);
        if (row == null) {
            throw new BusinessException("DEPOSIT_NOT_FOUND", "Unknown depositId", HttpStatus.BAD_REQUEST);
        }
        return row;
    }

    private Map<String, Object> lockByTx(UUID accountId, String txId) {
        Map<String, Object> row = jdbc.query(
                """
                SELECT id, coin, amount, status, tx_id
                FROM capital_deposit_arrivals
                WHERE tx_id = ? AND account_id = ?
                FOR UPDATE
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", rs.getLong("id"));
                    m.put("coin", rs.getString("coin"));
                    m.put("amount", rs.getBigDecimal("amount"));
                    m.put("status", (int) rs.getShort("status"));
                    m.put("txId", rs.getString("tx_id"));
                    return m;
                },
                txId,
                accountId);
        if (row == null) {
            throw new BusinessException("DEPOSIT_NOT_FOUND", "Unknown txId", HttpStatus.BAD_REQUEST);
        }
        return row;
    }

    private Map<String, Object> loadByTx(UUID accountId, String txId) {
        return jdbc.query(
                """
                SELECT id, coin, amount, status, tx_id
                FROM capital_deposit_arrivals
                WHERE tx_id = ? AND account_id = ?
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("depositId", rs.getLong("id"));
                    m.put("txId", rs.getString("tx_id"));
                    m.put("coin", rs.getString("coin"));
                    m.put("amount", rs.getBigDecimal("amount").stripTrailingZeros().toPlainString());
                    m.put("status", (int) rs.getShort("status"));
                    return m;
                },
                txId,
                accountId);
    }
}
