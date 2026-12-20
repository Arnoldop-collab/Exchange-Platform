package com.exchange.core.ledger.service;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.LedgerModels.BalanceView;
import com.exchange.core.ledger.LedgerModels.EntryLine;
import com.exchange.core.ledger.LedgerModels.LedgerTxResult;
import com.exchange.core.ledger.LedgerModels.PostingRequest;
import com.exchange.core.ledger.LedgerModels.ReservationResult;
import com.exchange.core.ledger.Money;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LedgerService {

    private final JdbcTemplate jdbc;

    public LedgerService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<BalanceView> listBalances(UUID accountId) {
        return jdbc.query(
                """
                SELECT asset_code, available, frozen
                FROM account_balances
                WHERE account_id = ?
                ORDER BY asset_code
                """,
                (rs, rowNum) -> new BalanceView(
                        rs.getString("asset_code"),
                        rs.getBigDecimal("available"),
                        rs.getBigDecimal("frozen")),
                accountId);
    }

    @Transactional
    public LedgerTxResult simulateDeposit(UUID accountId, String assetCode, BigDecimal amount, String idempotencyKey) {
        assertAccountLocalSpot(accountId);
        int scale = assetScale(assetCode);
        BigDecimal qty = positive(amount, scale);

        UUID userAvailable = ensureUserLedgerAccount(accountId, "USER_AVAILABLE", assetCode);
        UUID hotWallet = systemLedgerAccount("HOT_WALLET_SIM", assetCode);

        // Deposit: Dr HOT_WALLET_SIM / Cr USER_AVAILABLE
        LedgerTxResult tx = post(new PostingRequest(
                "DEPOSIT_SIM",
                accountId + ":" + assetCode,
                idempotencyKey,
                "simulate deposit",
                List.of(
                        new EntryLine(hotWallet, assetCode, qty, BigDecimal.ZERO),
                        new EntryLine(userAvailable, assetCode, BigDecimal.ZERO, qty))));

        if (!tx.reused()) {
            upsertBalanceDelta(accountId, assetCode, qty, BigDecimal.ZERO);
        }
        return tx;
    }

    /**
     * LOCAL simulate withdraw (mainnet signing remains disabled). Reverse of simulate deposit:
     * Dr USER_AVAILABLE / Cr HOT_WALLET_SIM. Idempotent; rejects insufficient available.
     * Allowed on LOCAL SPOT or FUNDING wallets (Binance walletType 0/1).
     */
    @Transactional
    public LedgerTxResult simulateWithdraw(
            UUID accountId, String assetCode, BigDecimal amount, String idempotencyKey) {
        assertAccountLocalSpotOrFunding(accountId);
        int scale = assetScale(assetCode);
        BigDecimal qty = positive(amount, scale);

        UUID existing = findTxIdByIdempotency(idempotencyKey);
        if (existing != null) {
            return new LedgerTxResult(existing, idempotencyKey, true);
        }

        BigDecimal available = currentAvailable(accountId, assetCode);
        if (available.compareTo(qty) < 0) {
            throw new BusinessException(
                    "INSUFFICIENT_BALANCE", "Insufficient available balance", HttpStatus.BAD_REQUEST);
        }

        UUID userAvailable = ensureUserLedgerAccount(accountId, "USER_AVAILABLE", assetCode);
        UUID hotWallet = systemLedgerAccount("HOT_WALLET_SIM", assetCode);

        LedgerTxResult tx = post(new PostingRequest(
                "WITHDRAW_SIM",
                accountId + ":" + assetCode,
                idempotencyKey,
                "simulate withdraw",
                List.of(
                        new EntryLine(userAvailable, assetCode, qty, BigDecimal.ZERO),
                        new EntryLine(hotWallet, assetCode, BigDecimal.ZERO, qty))));

        if (!tx.reused()) {
            upsertBalanceDelta(accountId, assetCode, qty.negate(), BigDecimal.ZERO);
        }
        return tx;
    }

    /**
     * LOCAL dust→BNB conversion. Each from-asset leg and the BNB/fee legs must balance
     * independently (double-entry). Idempotent via {@code idempotencyKey}.
     *
     * @param legs non-empty list of (fromAsset, amount, transferedBnb, feeBnb)
     */
    @Transactional
    public LedgerTxResult dustConvert(
            UUID accountId,
            String targetAsset,
            List<DustLeg> legs,
            String idempotencyKey) {
        assertAccountLocalSpotOrFunding(accountId);
        if (legs == null || legs.isEmpty()) {
            throw new BusinessException("INVALID_DUST", "No convertible assets", HttpStatus.BAD_REQUEST);
        }
        String target = targetAsset == null ? "BNB" : targetAsset.trim().toUpperCase();
        if (!"BNB".equals(target)) {
            throw new BusinessException("INVALID_DUST_TARGET", "Dust target must be BNB", HttpStatus.BAD_REQUEST);
        }

        UUID existing = findTxIdByIdempotency(idempotencyKey);
        if (existing != null) {
            return new LedgerTxResult(existing, idempotencyKey, true);
        }

        int bnbScale = assetScale(target);
        BigDecimal totalTransfered = BigDecimal.ZERO.setScale(bnbScale);
        BigDecimal totalFee = BigDecimal.ZERO.setScale(bnbScale);
        java.util.ArrayList<EntryLine> lines = new java.util.ArrayList<>();

        for (DustLeg leg : legs) {
            String from = leg.fromAsset().trim().toUpperCase();
            if (from.equals(target)) {
                throw new BusinessException("INVALID_DUST", "Cannot dust target asset", HttpStatus.BAD_REQUEST);
            }
            int fromScale = assetScale(from);
            BigDecimal amount = positive(leg.amount(), fromScale);
            BigDecimal transfered = Money.normalize(leg.transferedBnb(), bnbScale);
            BigDecimal fee = Money.normalize(leg.serviceChargeBnb(), bnbScale);
            if (transfered.signum() < 0 || fee.signum() < 0) {
                throw new BusinessException("INVALID_DUST", "Negative dust proceeds", HttpStatus.BAD_REQUEST);
            }
            if (transfered.add(fee).signum() <= 0) {
                throw new BusinessException("INVALID_DUST", "Dust proceeds must be positive", HttpStatus.BAD_REQUEST);
            }

            BigDecimal available = currentAvailable(accountId, from);
            if (available.compareTo(amount) < 0) {
                throw new BusinessException(
                        "INSUFFICIENT_BALANCE", "Insufficient available for " + from, HttpStatus.BAD_REQUEST);
            }

            UUID userFrom = ensureUserLedgerAccount(accountId, "USER_AVAILABLE", from);
            UUID hotFrom = systemLedgerAccount("HOT_WALLET_SIM", from);
            lines.add(new EntryLine(userFrom, from, amount, BigDecimal.ZERO));
            lines.add(new EntryLine(hotFrom, from, BigDecimal.ZERO, amount));

            totalTransfered = totalTransfered.add(transfered);
            totalFee = totalFee.add(fee);
        }

        BigDecimal grossBnb = totalTransfered.add(totalFee);
        UUID userBnb = ensureUserLedgerAccount(accountId, "USER_AVAILABLE", target);
        UUID hotBnb = systemLedgerAccount("HOT_WALLET_SIM", target);
        UUID feeBnb = systemLedgerAccount("FEE_REVENUE", target);
        lines.add(new EntryLine(hotBnb, target, grossBnb, BigDecimal.ZERO));
        if (totalTransfered.signum() > 0) {
            lines.add(new EntryLine(userBnb, target, BigDecimal.ZERO, totalTransfered));
        }
        if (totalFee.signum() > 0) {
            lines.add(new EntryLine(feeBnb, target, BigDecimal.ZERO, totalFee));
        }

        LedgerTxResult tx = post(new PostingRequest(
                "DUST_CONVERT",
                accountId.toString(),
                idempotencyKey,
                "LOCAL dust convert to " + target,
                lines));

        if (!tx.reused()) {
            for (DustLeg leg : legs) {
                String from = leg.fromAsset().trim().toUpperCase();
                BigDecimal amount = Money.normalize(leg.amount(), assetScale(from));
                upsertBalanceDelta(accountId, from, amount.negate(), BigDecimal.ZERO);
            }
            if (totalTransfered.signum() > 0) {
                upsertBalanceDelta(accountId, target, totalTransfered, BigDecimal.ZERO);
            }
        }
        return tx;
    }

    /** One dust conversion leg (from-asset → BNB proceeds + fee). */
    public record DustLeg(
            String fromAsset, BigDecimal amount, BigDecimal transferedBnb, BigDecimal serviceChargeBnb) {}

    /**
     * LOCAL asset dividend credit (direction=+1) or clawback debit (direction=-1).
     * Credit: Dr HOT_WALLET_SIM / Cr USER_AVAILABLE.
     * Debit:  Dr USER_AVAILABLE / Cr HOT_WALLET_SIM.
     */
    @Transactional
    public LedgerTxResult applyDividend(
            UUID accountId, String assetCode, BigDecimal amount, int direction, String idempotencyKey) {
        assertAccountLocalSpot(accountId);
        if (direction != 1 && direction != -1) {
            throw new BusinessException("INVALID_DIRECTION", "direction must be 1 or -1", HttpStatus.BAD_REQUEST);
        }
        int scale = assetScale(assetCode);
        BigDecimal qty = positive(amount, scale);

        UUID existing = findTxIdByIdempotency(idempotencyKey);
        if (existing != null) {
            return new LedgerTxResult(existing, idempotencyKey, true);
        }

        UUID userAvailable = ensureUserLedgerAccount(accountId, "USER_AVAILABLE", assetCode);
        UUID hotWallet = systemLedgerAccount("HOT_WALLET_SIM", assetCode);

        List<EntryLine> lines;
        if (direction == 1) {
            lines = List.of(
                    new EntryLine(hotWallet, assetCode, qty, BigDecimal.ZERO),
                    new EntryLine(userAvailable, assetCode, BigDecimal.ZERO, qty));
        } else {
            BigDecimal available = currentAvailable(accountId, assetCode);
            if (available.compareTo(qty) < 0) {
                throw new BusinessException(
                        "INSUFFICIENT_BALANCE", "Insufficient available for dividend clawback", HttpStatus.BAD_REQUEST);
            }
            lines = List.of(
                    new EntryLine(userAvailable, assetCode, qty, BigDecimal.ZERO),
                    new EntryLine(hotWallet, assetCode, BigDecimal.ZERO, qty));
        }

        LedgerTxResult tx = post(new PostingRequest(
                direction == 1 ? "DIVIDEND_CREDIT" : "DIVIDEND_DEBIT",
                accountId + ":" + assetCode,
                idempotencyKey,
                "LOCAL asset dividend",
                lines));

        if (!tx.reused()) {
            BigDecimal delta = direction == 1 ? qty : qty.negate();
            upsertBalanceDelta(accountId, assetCode, delta, BigDecimal.ZERO);
        }
        return tx;
    }

    /**
     * LOCAL Spot Convert: debit {@code fromAsset} and credit {@code toAsset} on the same SPOT account.
     * Per-asset balanced: Dr USER/Cr HOT (from); Dr HOT/Cr USER (to).
     */
    @Transactional
    public LedgerTxResult convertSpot(
            UUID accountId,
            String fromAsset,
            BigDecimal fromAmount,
            String toAsset,
            BigDecimal toAmount,
            String idempotencyKey) {
        // SPOT Convert + convert-transfer CARD(FUNDING) share the same double-entry path.
        assertAccountLocalSpotOrFunding(accountId);
        String from = fromAsset.trim().toUpperCase();
        String to = toAsset.trim().toUpperCase();
        if (from.equals(to)) {
            throw new BusinessException("INVALID_CONVERT", "fromAsset and toAsset must differ", HttpStatus.BAD_REQUEST);
        }
        int fromScale = assetScale(from);
        int toScale = assetScale(to);
        BigDecimal fromQty = positive(fromAmount, fromScale);
        BigDecimal toQty = positive(toAmount, toScale);

        UUID existing = findTxIdByIdempotency(idempotencyKey);
        if (existing != null) {
            return new LedgerTxResult(existing, idempotencyKey, true);
        }

        BigDecimal available = currentAvailable(accountId, from);
        if (available.compareTo(fromQty) < 0) {
            throw new BusinessException(
                    "INSUFFICIENT_BALANCE", "Insufficient available for convert", HttpStatus.BAD_REQUEST);
        }

        UUID userFrom = ensureUserLedgerAccount(accountId, "USER_AVAILABLE", from);
        UUID hotFrom = systemLedgerAccount("HOT_WALLET_SIM", from);
        UUID userTo = ensureUserLedgerAccount(accountId, "USER_AVAILABLE", to);
        UUID hotTo = systemLedgerAccount("HOT_WALLET_SIM", to);

        LedgerTxResult tx = post(new PostingRequest(
                "CONVERT",
                accountId + ":" + from + ":" + to,
                idempotencyKey,
                "LOCAL spot convert",
                List.of(
                        new EntryLine(userFrom, from, fromQty, BigDecimal.ZERO),
                        new EntryLine(hotFrom, from, BigDecimal.ZERO, fromQty),
                        new EntryLine(hotTo, to, toQty, BigDecimal.ZERO),
                        new EntryLine(userTo, to, BigDecimal.ZERO, toQty))));

        if (!tx.reused()) {
            upsertBalanceDelta(accountId, from, fromQty.negate(), BigDecimal.ZERO);
            upsertBalanceDelta(accountId, to, toQty, BigDecimal.ZERO);
        }
        return tx;
    }

    /**
     * LOCAL internal wallet transfer between two LOCAL accounts (same asset).
     * Double-entry: Dr from USER_AVAILABLE / Cr to USER_AVAILABLE.
     */
    @Transactional
    public LedgerTxResult walletTransfer(
            UUID fromAccountId,
            UUID toAccountId,
            String assetCode,
            BigDecimal amount,
            String bizType,
            String bizId,
            String idempotencyKey) {
        if (fromAccountId.equals(toAccountId)) {
            throw new BusinessException("INVALID_TRANSFER", "from and to accounts must differ", HttpStatus.BAD_REQUEST);
        }
        assertAccountLocalActive(fromAccountId);
        assertAccountLocalActive(toAccountId);
        int scale = assetScale(assetCode);
        BigDecimal qty = positive(amount, scale);

        UUID existing = findTxIdByIdempotency(idempotencyKey);
        if (existing != null) {
            return new LedgerTxResult(existing, idempotencyKey, true);
        }

        BigDecimal available = currentAvailable(fromAccountId, assetCode);
        if (available.compareTo(qty) < 0) {
            throw new BusinessException(
                    "INSUFFICIENT_BALANCE", "Insufficient available balance", HttpStatus.BAD_REQUEST);
        }

        UUID fromAvailable = ensureUserLedgerAccount(fromAccountId, "USER_AVAILABLE", assetCode);
        UUID toAvailable = ensureUserLedgerAccount(toAccountId, "USER_AVAILABLE", assetCode);

        LedgerTxResult tx = post(new PostingRequest(
                bizType,
                bizId,
                idempotencyKey,
                "wallet transfer " + assetCode,
                List.of(
                        new EntryLine(fromAvailable, assetCode, qty, BigDecimal.ZERO),
                        new EntryLine(toAvailable, assetCode, BigDecimal.ZERO, qty))));

        if (!tx.reused()) {
            upsertBalanceDelta(fromAccountId, assetCode, qty.negate(), BigDecimal.ZERO);
            upsertBalanceDelta(toAccountId, assetCode, qty, BigDecimal.ZERO);
        }
        return tx;
    }

    @Transactional
    public ReservationResult reserve(
            UUID accountId, String assetCode, BigDecimal amount, String bizType, String bizId, String idempotencyKey) {
        assertAccountLocalSpot(accountId);
        int scale = assetScale(assetCode);
        BigDecimal qty = positive(amount, scale);

        UUID existing = jdbc.query(
                "SELECT id FROM balance_reservations WHERE idempotency_key = ?",
                rs -> rs.next() ? (UUID) rs.getObject("id") : null,
                idempotencyKey);
        if (existing != null) {
            Map<String, Object> row = jdbc.queryForMap(
                    "SELECT asset_code, amount FROM balance_reservations WHERE id = ?", existing);
            return new ReservationResult(
                    existing, (String) row.get("asset_code"), (BigDecimal) row.get("amount"), true);
        }

        BigDecimal available = currentAvailable(accountId, assetCode);
        if (available.compareTo(qty) < 0) {
            throw new BusinessException("INSUFFICIENT_BALANCE", "Insufficient available balance", HttpStatus.BAD_REQUEST);
        }

        UUID userAvailable = ensureUserLedgerAccount(accountId, "USER_AVAILABLE", assetCode);
        UUID userFrozen = ensureUserLedgerAccount(accountId, "USER_FROZEN", assetCode);

        post(new PostingRequest(
                "RESERVE",
                bizId,
                "ledger:reserve:" + idempotencyKey,
                "reserve funds",
                List.of(
                        new EntryLine(userAvailable, assetCode, qty, BigDecimal.ZERO),
                        new EntryLine(userFrozen, assetCode, BigDecimal.ZERO, qty))));

        upsertBalanceDelta(accountId, assetCode, qty.negate(), qty);

        UUID reservationId = UUID.randomUUID();
        try {
            jdbc.update(
                    """
                    INSERT INTO balance_reservations
                      (id, account_id, asset_code, amount, remaining, status, biz_type, biz_id, idempotency_key)
                    VALUES (?, ?, ?, ?, ?, 'OPEN', ?, ?, ?)
                    """,
                    reservationId,
                    accountId,
                    assetCode,
                    qty,
                    qty,
                    bizType,
                    bizId,
                    idempotencyKey);
        } catch (DuplicateKeyException ex) {
            UUID id = jdbc.queryForObject(
                    "SELECT id FROM balance_reservations WHERE idempotency_key = ?", UUID.class, idempotencyKey);
            Map<String, Object> row = jdbc.queryForMap(
                    "SELECT asset_code, amount FROM balance_reservations WHERE id = ?", id);
            return new ReservationResult(id, (String) row.get("asset_code"), (BigDecimal) row.get("amount"), true);
        }
        return new ReservationResult(reservationId, assetCode, qty, false);
    }

    @Transactional
    public LedgerTxResult release(UUID reservationId, String idempotencyKey) {
        Map<String, Object> reservation = jdbc.query(
                """
                SELECT id, account_id, asset_code, remaining, status
                FROM balance_reservations WHERE id = ?
                FOR UPDATE
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    return Map.of(
                            "id", rs.getObject("id"),
                            "account_id", rs.getObject("account_id"),
                            "asset_code", rs.getString("asset_code"),
                            "remaining", rs.getBigDecimal("remaining"),
                            "status", rs.getString("status"));
                },
                reservationId);
        if (reservation == null) {
            throw new BusinessException("RESERVATION_NOT_FOUND", "Reservation not found", HttpStatus.NOT_FOUND);
        }
        if ("CLOSED".equals(reservation.get("status"))) {
            UUID existingTx = findTxIdByIdempotency(idempotencyKey);
            if (existingTx != null) {
                return new LedgerTxResult(existingTx, idempotencyKey, true);
            }
            return new LedgerTxResult(null, idempotencyKey, true);
        }

        UUID accountId = (UUID) reservation.get("account_id");
        String assetCode = (String) reservation.get("asset_code");
        BigDecimal remaining = (BigDecimal) reservation.get("remaining");
        if (remaining.signum() <= 0) {
            jdbc.update(
                    "UPDATE balance_reservations SET status='CLOSED', remaining=0, updated_at=NOW() WHERE id=?",
                    reservationId);
            return new LedgerTxResult(null, idempotencyKey, true);
        }

        UUID userAvailable = ensureUserLedgerAccount(accountId, "USER_AVAILABLE", assetCode);
        UUID userFrozen = ensureUserLedgerAccount(accountId, "USER_FROZEN", assetCode);

        LedgerTxResult tx = post(new PostingRequest(
                "RELEASE",
                reservationId.toString(),
                idempotencyKey,
                "release reservation",
                List.of(
                        new EntryLine(userFrozen, assetCode, remaining, BigDecimal.ZERO),
                        new EntryLine(userAvailable, assetCode, BigDecimal.ZERO, remaining))));

        if (!tx.reused()) {
            upsertBalanceDelta(accountId, assetCode, remaining, remaining.negate());
            jdbc.update(
                    "UPDATE balance_reservations SET status='CLOSED', remaining=0, updated_at=NOW() WHERE id=?",
                    reservationId);
        }
        return tx;
    }

    /**
     * Simplified spot settle for a BUY: consume reserved quote, credit base to buyer available.
     * Seller path will be expanded with OMS; M2 proves posting + projection invariants.
     */
    @Transactional
    public LedgerTxResult settleBuyFromReservation(
            UUID reservationId,
            UUID buyerAccountId,
            String baseAsset,
            String quoteAsset,
            BigDecimal baseQty,
            BigDecimal quoteCost,
            BigDecimal feeQuote,
            String tradeId) {
        String idempotencyKey = "settle:trade:" + tradeId + ":buy";
        UUID existing = findTxIdByIdempotency(idempotencyKey);
        if (existing != null) {
            return new LedgerTxResult(existing, idempotencyKey, true);
        }

        Map<String, Object> reservation = lockReservation(reservationId);
        assertReservation(reservation, buyerAccountId, quoteAsset);

        int quoteScale = assetScale(quoteAsset);
        int baseScale = assetScale(baseAsset);
        BigDecimal base = positive(baseQty, baseScale);
        BigDecimal quote = positive(quoteCost, quoteScale);
        BigDecimal fee = feeQuote == null ? BigDecimal.ZERO.setScale(quoteScale) : Money.normalize(feeQuote, quoteScale);
        if (fee.signum() < 0) {
            throw new BusinessException("INVALID_FEE", "Fee cannot be negative", HttpStatus.BAD_REQUEST);
        }
        BigDecimal totalQuote = quote.add(fee);
        BigDecimal remaining = (BigDecimal) reservation.get("remaining");
        if (remaining.compareTo(totalQuote) < 0) {
            throw new BusinessException("RESERVATION_INSUFFICIENT", "Reservation remaining insufficient", HttpStatus.BAD_REQUEST);
        }

        UUID buyerAvailableQuote = ensureUserLedgerAccount(buyerAccountId, "USER_AVAILABLE", quoteAsset);
        UUID buyerFrozenQuote = ensureUserLedgerAccount(buyerAccountId, "USER_FROZEN", quoteAsset);
        UUID buyerAvailableBase = ensureUserLedgerAccount(buyerAccountId, "USER_AVAILABLE", baseAsset);
        UUID hotWalletBase = systemLedgerAccount("HOT_WALLET_SIM", baseAsset);
        UUID feeRevenue = systemLedgerAccount("FEE_REVENUE", quoteAsset);
        if (buyerAvailableQuote.equals(buyerFrozenQuote)) {
            throw new IllegalStateException("available/frozen ledger accounts must differ");
        }

        java.util.ArrayList<EntryLine> lines = new java.util.ArrayList<>();
        lines.add(new EntryLine(buyerFrozenQuote, quoteAsset, totalQuote, BigDecimal.ZERO));
        if (fee.signum() > 0) {
            lines.add(new EntryLine(feeRevenue, quoteAsset, BigDecimal.ZERO, fee));
        }
        lines.add(new EntryLine(systemLedgerAccount("HOT_WALLET_SIM", quoteAsset), quoteAsset, BigDecimal.ZERO, quote));
        lines.add(new EntryLine(hotWalletBase, baseAsset, base, BigDecimal.ZERO));
        lines.add(new EntryLine(buyerAvailableBase, baseAsset, BigDecimal.ZERO, base));

        LedgerTxResult tx = post(new PostingRequest(
                "SETTLE_BUY", tradeId, idempotencyKey, "settle buy from reservation", lines));

        if (!tx.reused()) {
            upsertBalanceDelta(buyerAccountId, quoteAsset, BigDecimal.ZERO, totalQuote.negate());
            upsertBalanceDelta(buyerAccountId, baseAsset, base, BigDecimal.ZERO);
            reduceReservation(reservationId, remaining, totalQuote);
        }
        return tx;
    }

    @Transactional
    public LedgerTxResult settleSellFromReservation(
            UUID reservationId,
            UUID sellerAccountId,
            String baseAsset,
            String quoteAsset,
            BigDecimal baseQty,
            BigDecimal quoteProceeds,
            BigDecimal feeQuote,
            String tradeId) {
        String idempotencyKey = "settle:trade:" + tradeId + ":sell";
        UUID existing = findTxIdByIdempotency(idempotencyKey);
        if (existing != null) {
            return new LedgerTxResult(existing, idempotencyKey, true);
        }

        Map<String, Object> reservation = lockReservation(reservationId);
        assertReservation(reservation, sellerAccountId, baseAsset);

        int quoteScale = assetScale(quoteAsset);
        int baseScale = assetScale(baseAsset);
        BigDecimal base = positive(baseQty, baseScale);
        BigDecimal quote = positive(quoteProceeds, quoteScale);
        BigDecimal fee = feeQuote == null ? BigDecimal.ZERO.setScale(quoteScale) : Money.normalize(feeQuote, quoteScale);
        if (fee.signum() < 0) {
            throw new BusinessException("INVALID_FEE", "Fee cannot be negative", HttpStatus.BAD_REQUEST);
        }
        if (fee.compareTo(quote) > 0) {
            throw new BusinessException("INVALID_FEE", "Fee exceeds quote proceeds", HttpStatus.BAD_REQUEST);
        }
        BigDecimal remaining = (BigDecimal) reservation.get("remaining");
        if (remaining.compareTo(base) < 0) {
            throw new BusinessException("RESERVATION_INSUFFICIENT", "Reservation remaining insufficient", HttpStatus.BAD_REQUEST);
        }

        BigDecimal netQuote = quote.subtract(fee);
        UUID sellerFrozenBase = ensureUserLedgerAccount(sellerAccountId, "USER_FROZEN", baseAsset);
        UUID sellerAvailableQuote = ensureUserLedgerAccount(sellerAccountId, "USER_AVAILABLE", quoteAsset);
        UUID hotWalletBase = systemLedgerAccount("HOT_WALLET_SIM", baseAsset);
        UUID hotWalletQuote = systemLedgerAccount("HOT_WALLET_SIM", quoteAsset);
        UUID feeRevenue = systemLedgerAccount("FEE_REVENUE", quoteAsset);

        java.util.ArrayList<EntryLine> lines = new java.util.ArrayList<>();
        lines.add(new EntryLine(sellerFrozenBase, baseAsset, base, BigDecimal.ZERO));
        lines.add(new EntryLine(hotWalletBase, baseAsset, BigDecimal.ZERO, base));
        lines.add(new EntryLine(hotWalletQuote, quoteAsset, quote, BigDecimal.ZERO));
        if (fee.signum() > 0) {
            lines.add(new EntryLine(feeRevenue, quoteAsset, BigDecimal.ZERO, fee));
        }
        if (netQuote.signum() > 0) {
            lines.add(new EntryLine(sellerAvailableQuote, quoteAsset, BigDecimal.ZERO, netQuote));
        }

        LedgerTxResult tx = post(new PostingRequest(
                "SETTLE_SELL", tradeId, idempotencyKey, "settle sell from reservation", lines));

        if (!tx.reused()) {
            upsertBalanceDelta(sellerAccountId, baseAsset, BigDecimal.ZERO, base.negate());
            if (netQuote.signum() > 0) {
                upsertBalanceDelta(sellerAccountId, quoteAsset, netQuote, BigDecimal.ZERO);
            }
            reduceReservation(reservationId, remaining, base);
        }
        return tx;
    }

    private Map<String, Object> lockReservation(UUID reservationId) {
        Map<String, Object> reservation = jdbc.query(
                """
                SELECT account_id, asset_code, remaining, status
                FROM balance_reservations WHERE id = ? FOR UPDATE
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    return Map.of(
                            "account_id", rs.getObject("account_id"),
                            "asset_code", rs.getString("asset_code"),
                            "remaining", rs.getBigDecimal("remaining"),
                            "status", rs.getString("status"));
                },
                reservationId);
        if (reservation == null) {
            throw new BusinessException("RESERVATION_NOT_FOUND", "Reservation not found", HttpStatus.NOT_FOUND);
        }
        return reservation;
    }

    private void assertReservation(Map<String, Object> reservation, UUID accountId, String assetCode) {
        if (!accountId.equals(reservation.get("account_id"))) {
            throw new BusinessException("RESERVATION_ACCOUNT_MISMATCH", "Reservation account mismatch", HttpStatus.BAD_REQUEST);
        }
        if (!assetCode.equals(reservation.get("asset_code"))) {
            throw new BusinessException("RESERVATION_ASSET_MISMATCH", "Reservation asset mismatch", HttpStatus.BAD_REQUEST);
        }
        if ("CLOSED".equals(reservation.get("status"))) {
            throw new BusinessException("RESERVATION_CLOSED", "Reservation already closed", HttpStatus.CONFLICT);
        }
    }

    private void reduceReservation(UUID reservationId, BigDecimal remaining, BigDecimal used) {
        BigDecimal newRemaining = remaining.subtract(used);
        if (newRemaining.signum() == 0) {
            jdbc.update(
                    "UPDATE balance_reservations SET remaining=0, status='CLOSED', updated_at=NOW() WHERE id=?",
                    reservationId);
        } else {
            jdbc.update(
                    "UPDATE balance_reservations SET remaining=?, updated_at=NOW() WHERE id=?",
                    newRemaining,
                    reservationId);
        }
    }

    @Transactional
    public LedgerTxResult post(PostingRequest request) {
        UUID existing = findTxIdByIdempotency(request.idempotencyKey());
        if (existing != null) {
            return new LedgerTxResult(existing, request.idempotencyKey(), true);
        }
        if (request.entries() == null || request.entries().size() < 2) {
            throw new BusinessException("INVALID_POSTING", "At least two ledger entries required", HttpStatus.BAD_REQUEST);
        }

        BigDecimal debitSum = BigDecimal.ZERO;
        BigDecimal creditSum = BigDecimal.ZERO;
        for (EntryLine line : request.entries()) {
            if (line.debit().signum() < 0 || line.credit().signum() < 0) {
                throw new BusinessException("INVALID_ENTRY", "Debit/credit cannot be negative", HttpStatus.BAD_REQUEST);
            }
            if (line.debit().signum() > 0 && line.credit().signum() > 0) {
                throw new BusinessException("INVALID_ENTRY", "Entry cannot have both debit and credit", HttpStatus.BAD_REQUEST);
            }
            if (line.debit().signum() == 0 && line.credit().signum() == 0) {
                throw new BusinessException("INVALID_ENTRY", "Entry amount required", HttpStatus.BAD_REQUEST);
            }
            debitSum = debitSum.add(line.debit());
            creditSum = creditSum.add(line.credit());
        }
        if (debitSum.compareTo(creditSum) != 0) {
            throw new BusinessException("UNBALANCED_ENTRY", "Ledger transaction is not balanced", HttpStatus.BAD_REQUEST);
        }

        UUID txId = UUID.randomUUID();
        try {
            jdbc.update(
                    """
                    INSERT INTO ledger_transactions (id, biz_type, biz_id, idempotency_key, memo)
                    VALUES (?, ?, ?, ?, ?)
                    """,
                    txId,
                    request.bizType(),
                    request.bizId(),
                    request.idempotencyKey(),
                    request.memo());
        } catch (DuplicateKeyException ex) {
            UUID id = findTxIdByIdempotency(request.idempotencyKey());
            return new LedgerTxResult(id, request.idempotencyKey(), true);
        }

        for (EntryLine line : request.entries()) {
            jdbc.update(
                    """
                    INSERT INTO ledger_entries (tx_id, ledger_account_id, asset_code, debit, credit)
                    VALUES (?, ?, ?, ?, ?)
                    """,
                    txId,
                    line.ledgerAccountId(),
                    line.assetCode(),
                    line.debit(),
                    line.credit());
        }
        return new LedgerTxResult(txId, request.idempotencyKey(), false);
    }

    public boolean isTransactionBalanced(UUID txId) {
        Map<String, Object> sums = jdbc.queryForMap(
                "SELECT COALESCE(SUM(debit),0) AS d, COALESCE(SUM(credit),0) AS c FROM ledger_entries WHERE tx_id = ?",
                txId);
        BigDecimal d = (BigDecimal) sums.get("d");
        BigDecimal c = (BigDecimal) sums.get("c");
        return d.compareTo(c) == 0;
    }

    private void assertAccountLocalSpot(UUID accountId) {
        Integer ok = jdbc.query(
                "SELECT 1 FROM accounts WHERE id=? AND account_type='SPOT' AND mode='LOCAL' AND status='ACTIVE'",
                rs -> rs.next() ? 1 : null,
                accountId);
        if (ok == null) {
            throw new BusinessException("ACCOUNT_INVALID", "Active LOCAL SPOT account required", HttpStatus.BAD_REQUEST);
        }
    }

    private void assertAccountLocalSpotOrFunding(UUID accountId) {
        Integer ok = jdbc.query(
                """
                SELECT 1 FROM accounts
                WHERE id=? AND mode='LOCAL' AND status='ACTIVE'
                  AND account_type IN ('SPOT', 'FUNDING')
                """,
                rs -> rs.next() ? 1 : null,
                accountId);
        if (ok == null) {
            throw new BusinessException(
                    "ACCOUNT_INVALID",
                    "Active LOCAL SPOT or FUNDING account required",
                    HttpStatus.BAD_REQUEST);
        }
    }

    private void assertAccountLocalActive(UUID accountId) {
        Integer ok = jdbc.query(
                "SELECT 1 FROM accounts WHERE id=? AND mode='LOCAL' AND status='ACTIVE'",
                rs -> rs.next() ? 1 : null,
                accountId);
        if (ok == null) {
            throw new BusinessException(
                    "ACCOUNT_INVALID", "Active LOCAL account required", HttpStatus.BAD_REQUEST);
        }
    }

    private int assetScale(String assetCode) {
        Integer scale = jdbc.query(
                "SELECT precision_scale FROM assets WHERE code=? AND status='ENABLED'",
                rs -> rs.next() ? rs.getInt(1) : null,
                assetCode);
        if (scale == null) {
            throw new BusinessException("ASSET_INVALID", "Asset not enabled: " + assetCode, HttpStatus.BAD_REQUEST);
        }
        return scale;
    }

    private BigDecimal currentAvailable(UUID accountId, String assetCode) {
        BigDecimal available = jdbc.query(
                "SELECT available FROM account_balances WHERE account_id=? AND asset_code=?",
                rs -> rs.next() ? rs.getBigDecimal(1) : null,
                accountId,
                assetCode);
        return available == null ? BigDecimal.ZERO : available;
    }

    private void upsertBalanceDelta(UUID accountId, String assetCode, BigDecimal availableDelta, BigDecimal frozenDelta) {
        int updated = jdbc.update(
                """
                UPDATE account_balances
                SET available = available + ?, frozen = frozen + ?, updated_at = NOW()
                WHERE account_id = ? AND asset_code = ?
                """,
                availableDelta,
                frozenDelta,
                accountId,
                assetCode);
        if (updated == 0) {
            jdbc.update(
                    """
                    INSERT INTO account_balances (account_id, asset_code, available, frozen)
                    VALUES (?, ?, ?, ?)
                    """,
                    accountId,
                    assetCode,
                    availableDelta,
                    frozenDelta);
        }
        Map<String, Object> bal = jdbc.queryForMap(
                "SELECT available, frozen FROM account_balances WHERE account_id=? AND asset_code=?",
                accountId,
                assetCode);
        BigDecimal available = (BigDecimal) bal.get("available");
        BigDecimal frozen = (BigDecimal) bal.get("frozen");
        if (available.signum() < 0 || frozen.signum() < 0) {
            throw new BusinessException("BALANCE_NEGATIVE", "Balance would become negative", HttpStatus.CONFLICT);
        }
    }

    private UUID ensureUserLedgerAccount(UUID ownerAccountId, String accountClass, String assetCode) {
        String code = "USER:" + accountClass + ":" + ownerAccountId + ":" + assetCode + ":LOCAL";
        UUID existing = jdbc.query(
                "SELECT id FROM ledger_accounts WHERE account_code = ?",
                rs -> rs.next() ? (UUID) rs.getObject(1) : null,
                code);
        if (existing != null) {
            return existing;
        }
        UUID id = UUID.randomUUID();
        try {
            jdbc.update(
                    """
                    INSERT INTO ledger_accounts (id, account_code, owner_account_id, account_class, asset_code, mode)
                    VALUES (?, ?, ?, ?, ?, 'LOCAL')
                    """,
                    id,
                    code,
                    ownerAccountId,
                    accountClass,
                    assetCode);
            return id;
        } catch (DuplicateKeyException ex) {
            return jdbc.queryForObject("SELECT id FROM ledger_accounts WHERE account_code = ?", UUID.class, code);
        }
    }

    private UUID systemLedgerAccount(String accountClass, String assetCode) {
        String code = "SYS:" + accountClass + ":" + assetCode + ":LOCAL";
        UUID id = jdbc.query(
                "SELECT id FROM ledger_accounts WHERE account_code = ?",
                rs -> rs.next() ? (UUID) rs.getObject(1) : null,
                code);
        if (id == null) {
            throw new BusinessException("SYSTEM_ACCOUNT_MISSING", "Missing system ledger account: " + code, HttpStatus.INTERNAL_SERVER_ERROR);
        }
        return id;
    }

    private UUID findTxIdByIdempotency(String idempotencyKey) {
        return jdbc.query(
                "SELECT id FROM ledger_transactions WHERE idempotency_key = ?",
                rs -> rs.next() ? (UUID) rs.getObject(1) : null,
                idempotencyKey);
    }

    private BigDecimal positive(BigDecimal amount, int scale) {
        try {
            return Money.requirePositive(amount, scale);
        } catch (IllegalArgumentException ex) {
            throw new BusinessException("INVALID_AMOUNT", ex.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }
}
