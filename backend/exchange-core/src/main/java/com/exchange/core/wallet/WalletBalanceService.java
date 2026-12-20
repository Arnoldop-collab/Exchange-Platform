package com.exchange.core.wallet;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.LedgerModels.BalanceView;
import com.exchange.core.ledger.service.LedgerService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Binance Spot {@code GET /sapi/v1/asset/wallet/balance} (LOCAL).
 *
 * <p>Wallet {@code balance} is USD-notional of free+locked using LOCAL reference rates.
 * When {@code needBalanceDetail}, {@code assetBalances.withdrawing} is Pending Top-Up (status 7)
 * for that wallet account.
 */
@Service
public class WalletBalanceService {

    private final JdbcTemplate jdbc;
    private final LedgerService ledgerService;
    private final AssetTransferService assetTransferService;
    private final CapitalConfigService capitalConfigService;

    public WalletBalanceService(
            JdbcTemplate jdbc,
            LedgerService ledgerService,
            AssetTransferService assetTransferService,
            CapitalConfigService capitalConfigService) {
        this.jdbc = jdbc;
        this.ledgerService = ledgerService;
        this.assetTransferService = assetTransferService;
        this.capitalConfigService = capitalConfigService;
    }

    public List<Map<String, Object>> balances(UUID userId, String quoteAsset, boolean needBalanceDetail) {
        UUID spotId = requireSpot(userId);
        UUID fundingId = assetTransferService.ensureFundingAccount(userId);
        String quote = (quoteAsset == null || quoteAsset.isBlank()) ? "BTC" : quoteAsset.trim().toUpperCase();
        // quoteAsset is accepted for Binance parity; LOCAL valuation remains USD-notional.
        if (!"BTC".equals(quote) && !"USDT".equals(quote)) {
            throw new BusinessException(
                    "QUOTE_UNSUPPORTED", "quoteAsset must be BTC or USDT (LOCAL)", HttpStatus.BAD_REQUEST);
        }

        List<Map<String, Object>> out = new ArrayList<>(2);
        out.add(walletRow("Spot", true, spotId, needBalanceDetail, quote));
        out.add(walletRow("Funding", true, fundingId, needBalanceDetail, quote));
        return out;
    }

    private Map<String, Object> walletRow(
            String walletName, boolean activate, UUID accountId, boolean detail, String quote) {
        List<BalanceView> bals = ledgerService.listBalances(accountId);
        Map<String, BigDecimal> withdrawingByCoin =
                detail ? capitalConfigService.pendingWithdrawingByAccount(accountId) : Map.of();
        BigDecimal usd = BigDecimal.ZERO;
        List<Map<String, Object>> assetBalances = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (BalanceView b : bals) {
            BigDecimal free = nz(b.available());
            BigDecimal locked = nz(b.frozen());
            BigDecimal total = free.add(locked);
            BigDecimal withdrawing = withdrawingByCoin.getOrDefault(b.assetCode(), BigDecimal.ZERO);
            if (total.signum() == 0 && withdrawing.signum() == 0) {
                continue;
            }
            try {
                if (total.signum() != 0) {
                    usd = usd.add(WithdrawQuotaService.toUsd(b.assetCode(), total));
                }
            } catch (BusinessException ignored) {
                // skip assets without LOCAL USD rate in aggregate
            }
            if (detail) {
                assetBalances.add(assetBalanceRow(b.assetCode(), free, locked, withdrawing));
                seen.add(b.assetCode());
            }
        }
        if (detail) {
            for (Map.Entry<String, BigDecimal> e : withdrawingByCoin.entrySet()) {
                if (seen.contains(e.getKey()) || e.getValue() == null || e.getValue().signum() == 0) {
                    continue;
                }
                // Pending withdraw with zero free/locked still appears in assetBalances.
                assetBalances.add(
                        assetBalanceRow(e.getKey(), BigDecimal.ZERO, BigDecimal.ZERO, e.getValue()));
            }
        }
        BigDecimal display;
        if ("BTC".equals(quote)) {
            display = usd.divide(new BigDecimal("65000"), 8, RoundingMode.HALF_UP);
        } else {
            display = usd.setScale(8, RoundingMode.HALF_UP);
        }
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("activate", activate);
        row.put("balance", plain(display));
        row.put("walletName", walletName);
        if (detail) {
            row.put("assetBalances", assetBalances);
        }
        return row;
    }

    private static Map<String, Object> assetBalanceRow(
            String asset, BigDecimal free, BigDecimal locked, BigDecimal withdrawing) {
        Map<String, Object> ab = new LinkedHashMap<>();
        ab.put("asset", asset);
        ab.put("free", plain(free));
        ab.put("locked", plain(locked));
        ab.put("freeze", "0");
        ab.put("withdrawing", plain(nz(withdrawing)));
        return ab;
    }

    private UUID requireSpot(UUID userId) {
        UUID id = jdbc.query(
                """
                SELECT id FROM accounts
                WHERE user_id = ? AND account_type = 'SPOT' AND mode = 'LOCAL' AND status = 'ACTIVE'
                LIMIT 1
                """,
                rs -> rs.next() ? (UUID) rs.getObject(1) : null,
                userId);
        if (id == null) {
            throw new BusinessException("ACCOUNT_MISSING", "Spot account missing", HttpStatus.NOT_FOUND);
        }
        return id;
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private static String plain(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString();
    }
}
