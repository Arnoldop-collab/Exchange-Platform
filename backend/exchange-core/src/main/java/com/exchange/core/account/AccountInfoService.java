package com.exchange.core.account;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.LedgerModels.BalanceView;
import com.exchange.core.ledger.service.LedgerService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Binance Spot–style {@code GET /api/v3/account} projection for LOCAL SPOT accounts.
 */
@Service
public class AccountInfoService {

    private final JdbcTemplate jdbc;
    private final LedgerService ledgerService;

    public AccountInfoService(JdbcTemplate jdbc, LedgerService ledgerService) {
        this.jdbc = jdbc;
        this.ledgerService = ledgerService;
    }

    public Map<String, Object> account(UUID userId, boolean omitZeroBalances) {
        Map<String, Object> acct = jdbc.query(
                """
                SELECT id, account_type, mode, status, created_at
                FROM accounts
                WHERE user_id = ? AND account_type = 'SPOT' AND mode = 'LOCAL' AND status = 'ACTIVE'
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", rs.getObject("id"));
                    m.put("accountType", rs.getString("account_type"));
                    m.put("mode", rs.getString("mode"));
                    m.put("status", rs.getString("status"));
                    // Snapshot time: request clock (Binance updateTime is last balance change; LOCAL uses now).
                    m.put("updateTime", System.currentTimeMillis());
                    return m;
                },
                userId);
        if (acct == null) {
            throw new BusinessException("ACCOUNT_MISSING", "Spot account missing", HttpStatus.NOT_FOUND);
        }
        UUID accountId = (UUID) acct.get("id");

        int makerBps = 10;
        int takerBps = 10;
        Map<String, Object> fees = jdbc.query(
                """
                SELECT maker_fee_bps, taker_fee_bps
                FROM symbols
                WHERE status = 'TRADING'
                ORDER BY symbol
                LIMIT 1
                """,
                rs -> rs.next()
                        ? Map.of(
                                "maker", rs.getInt("maker_fee_bps"),
                                "taker", rs.getInt("taker_fee_bps"))
                        : null);
        if (fees != null) {
            makerBps = ((Number) fees.get("maker")).intValue();
            takerBps = ((Number) fees.get("taker")).intValue();
        }

        List<Map<String, Object>> balances = new ArrayList<>();
        for (BalanceView b : ledgerService.listBalances(accountId)) {
            BigDecimal free = nz(b.available());
            BigDecimal locked = nz(b.frozen());
            if (omitZeroBalances && free.signum() == 0 && locked.signum() == 0) {
                continue;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("asset", b.assetCode());
            row.put("free", plain(free));
            row.put("locked", plain(locked));
            balances.add(row);
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("makerCommission", makerBps);
        body.put("takerCommission", takerBps);
        body.put("buyerCommission", 0);
        body.put("sellerCommission", 0);
        Map<String, Object> rates = new LinkedHashMap<>();
        rates.put("maker", rateFromBps(makerBps));
        rates.put("taker", rateFromBps(takerBps));
        rates.put("buyer", rateFromBps(0));
        rates.put("seller", rateFromBps(0));
        body.put("commissionRates", rates);
        body.put("canTrade", true);
        body.put("canWithdraw", false); // mainnet withdraw disabled by default
        body.put("canDeposit", true);
        body.put("brokered", false);
        body.put("requireSelfTradePrevention", false);
        body.put("preventSor", false);
        body.put("updateTime", acct.get("updateTime"));
        body.put("accountType", "SPOT");
        body.put("balances", balances);
        body.put("permissions", List.of("SPOT"));
        body.put("uid", userId.toString());
        body.put("accountId", accountId.toString());
        body.put("source", "LOCAL");
        return body;
    }

    static String rateFromBps(int bps) {
        return BigDecimal.valueOf(bps)
                .divide(BigDecimal.valueOf(10_000), 8, RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString();
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private static String plain(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString();
    }
}
