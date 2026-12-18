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

    /** Public Binance Spot BNB fee discount ratio when spot BNB burn is enabled. */
    public static final String BNB_DISCOUNT_ASSET = "BNB";
    public static final String BNB_DISCOUNT_RATE = "0.25";

    private final JdbcTemplate jdbc;
    private final LedgerService ledgerService;
    private final BnbBurnService bnbBurnService;
    private final VipFeeService vipFeeService;

    public AccountInfoService(
            JdbcTemplate jdbc,
            LedgerService ledgerService,
            BnbBurnService bnbBurnService,
            VipFeeService vipFeeService) {
        this.jdbc = jdbc;
        this.ledgerService = ledgerService;
        this.bnbBurnService = bnbBurnService;
        this.vipFeeService = vipFeeService;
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
        int vip = vipFeeService.vipLevel(userId);
        makerBps = VipFeeService.applyDiscount(makerBps, vip);
        takerBps = VipFeeService.applyDiscount(takerBps, vip);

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

    /**
     * Binance Spot {@code GET /api/v3/account/commission}: per-symbol commission rates.
     * LOCAL: standard rates from {@code symbols.*_fee_bps}; BNB discount when {@code spotBNBBurn}.
     */
    public Map<String, Object> commission(UUID userId, String symbol) {
        if (symbol == null || symbol.isBlank()) {
            throw new BusinessException("SYMBOL_REQUIRED", "symbol is required", HttpStatus.BAD_REQUEST);
        }
        String sym = symbol.trim().toUpperCase();
        // Ensure caller has a spot account (USER_DATA semantics).
        Boolean hasAcct = jdbc.query(
                """
                SELECT 1 FROM accounts
                WHERE user_id = ? AND account_type = 'SPOT' AND mode = 'LOCAL' AND status = 'ACTIVE'
                LIMIT 1
                """,
                rs -> rs.next() ? Boolean.TRUE : Boolean.FALSE,
                userId);
        if (!Boolean.TRUE.equals(hasAcct)) {
            throw new BusinessException("ACCOUNT_MISSING", "Spot account missing", HttpStatus.NOT_FOUND);
        }
        Map<String, Object> fees = jdbc.query(
                """
                SELECT maker_fee_bps, taker_fee_bps
                FROM symbols
                WHERE symbol = ?
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    return Map.of(
                            "maker", rs.getInt("maker_fee_bps"),
                            "taker", rs.getInt("taker_fee_bps"));
                },
                sym);
        if (fees == null) {
            throw new BusinessException("SYMBOL_NOT_FOUND", "Unknown symbol: " + sym, HttpStatus.BAD_REQUEST);
        }
        int makerBps = ((Number) fees.get("maker")).intValue();
        int takerBps = ((Number) fees.get("taker")).intValue();
        int vip = vipFeeService.vipLevel(userId);
        makerBps = VipFeeService.applyDiscount(makerBps, vip);
        takerBps = VipFeeService.applyDiscount(takerBps, vip);
        boolean spotBnbBurn = bnbBurnService.isSpotBnbBurn(userId);
        return commissionBody(sym, makerBps, takerBps, spotBnbBurn);
    }

    static Map<String, Object> commissionBody(String symbol, int makerBps, int takerBps) {
        return commissionBody(symbol, makerBps, takerBps, false);
    }

    static Map<String, Object> commissionBody(
            String symbol, int makerBps, int takerBps, boolean spotBnbBurn) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("symbol", symbol);
        body.put("standardCommission", rateQuad(makerBps, takerBps, 0, 0));
        body.put("specialCommission", rateQuad(0, 0, 0, 0));
        body.put("taxCommission", rateQuad(0, 0, 0, 0));
        Map<String, Object> discount = new LinkedHashMap<>();
        if (spotBnbBurn) {
            discount.put("enabledForAccount", true);
            discount.put("enabledForSymbol", true);
            discount.put("discountAsset", BNB_DISCOUNT_ASSET);
            discount.put("discount", BNB_DISCOUNT_RATE);
        } else {
            discount.put("enabledForAccount", false);
            discount.put("enabledForSymbol", false);
            discount.put("discountAsset", null);
            discount.put("discount", "0");
        }
        body.put("discount", discount);
        body.put("source", "LOCAL");
        return body;
    }

    static Map<String, Object> rateQuad(int makerBps, int takerBps, int buyerBps, int sellerBps) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("maker", rateFromBps(makerBps));
        m.put("taker", rateFromBps(takerBps));
        m.put("buyer", rateFromBps(buyerBps));
        m.put("seller", rateFromBps(sellerBps));
        return m;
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
