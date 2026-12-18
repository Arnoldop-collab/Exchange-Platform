package com.exchange.core.wallet;

import com.exchange.core.account.VipFeeService;
import com.exchange.core.common.api.BusinessException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Binance Spot {@code GET /sapi/v1/capital/withdraw/quota} (LOCAL).
 *
 * <p>USD conversion uses fixed LOCAL reference rates — not live market prices.
 * VIP multipliers follow publicly documented relative VIP withdrawal-limit ratios
 * (Regular=1x … VIP9=12x), applied to the account base {@code withdraw_quota_usd}.
 */
@Service
public class WithdrawQuotaService {

    public static final BigDecimal DEFAULT_QUOTA_USD = new BigDecimal("10000");

    private final JdbcTemplate jdbc;

    public WithdrawQuotaService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Map<String, Object> quota(UUID userId) {
        SpotRow spot = requireSpot(userId);
        BigDecimal used = usedQuotaUsd(userId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("wdQuota", plain(spot.effectiveQuotaUsd()));
        out.put("usedWdQuota", plain(used));
        out.put("vipLevel", spot.vipLevel());
        out.put("baseWdQuota", plain(spot.baseQuotaUsd()));
        return out;
    }

    /** Reject when remaining 24h USD quota is insufficient for this withdraw. */
    public void assertWithinQuota(UUID userId, String coin, BigDecimal amount) {
        SpotRow spot = requireSpot(userId);
        BigDecimal add = toUsd(coin, amount);
        BigDecimal used = usedQuotaUsd(userId);
        if (used.add(add).compareTo(spot.effectiveQuotaUsd()) > 0) {
            throw new BusinessException(
                    "WITHDRAW_QUOTA_EXCEEDED",
                    "24h withdraw quota exceeded (LOCAL wdQuota)",
                    HttpStatus.BAD_REQUEST);
        }
    }

    /**
     * Public VIP 24h withdrawal-limit ratios vs Regular (LOCAL base).
     * VIP0–3: 1x; VIP4: 2x; VIP5: 3x; VIP6: 5x; VIP7: 8x; VIP8: 10x; VIP9: 12x.
     */
    public static int vipQuotaMultiplier(int vipLevel) {
        int v = Math.max(0, Math.min(vipLevel, VipFeeService.MAX_VIP_LEVEL));
        return switch (v) {
            case 0, 1, 2, 3 -> 1;
            case 4 -> 2;
            case 5 -> 3;
            case 6 -> 5;
            case 7 -> 8;
            case 8 -> 10;
            default -> 12; // VIP 9
        };
    }

    static BigDecimal effectiveQuota(BigDecimal baseQuotaUsd, int vipLevel) {
        BigDecimal base = baseQuotaUsd == null || baseQuotaUsd.signum() <= 0
                ? DEFAULT_QUOTA_USD
                : baseQuotaUsd;
        return base.multiply(BigDecimal.valueOf(vipQuotaMultiplier(vipLevel)))
                .setScale(8, RoundingMode.HALF_UP);
    }

    BigDecimal usedQuotaUsd(UUID userId) {
        List<Map<String, Object>> rows = jdbc.query(
                """
                SELECT wa.coin, COALESCE(wa.amount, le.debit) AS amount
                FROM capital_withdraw_applies wa
                JOIN accounts a ON a.id = wa.account_id
                JOIN ledger_entries le
                  ON le.tx_id = wa.ledger_tx_id
                 AND le.asset_code = wa.coin
                 AND le.debit > 0
                WHERE a.user_id = ?
                  AND a.mode = 'LOCAL'
                  AND a.account_type IN ('SPOT', 'FUNDING')
                  AND COALESCE(wa.status, 6) IN (6, 7)
                  AND wa.created_at >= NOW() - INTERVAL '24 hours'
                """,
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("coin", rs.getString("coin"));
                    m.put("amount", rs.getBigDecimal("amount"));
                    return m;
                },
                userId);
        BigDecimal sum = BigDecimal.ZERO;
        for (Map<String, Object> row : rows) {
            sum = sum.add(toUsd((String) row.get("coin"), (BigDecimal) row.get("amount")));
        }
        return sum.setScale(8, RoundingMode.HALF_UP);
    }

    static BigDecimal toUsd(String coin, BigDecimal amount) {
        if (coin == null || amount == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal rate = usdRate(coin.trim().toUpperCase());
        return amount.multiply(rate).setScale(8, RoundingMode.HALF_UP);
    }

    /**
     * LOCAL USD reference rates for quota valuation (not live market).
     * Stablecoins = 1; majors use fixed table; unknown assets rejected on apply path.
     */
    static BigDecimal usdRate(String asset) {
        return switch (asset) {
            case "USDT", "USDC", "BUSD", "FDUSD", "TUSD", "DAI" -> BigDecimal.ONE;
            case "BTC" -> new BigDecimal("65000");
            case "ETH" -> new BigDecimal("3500");
            case "BNB" -> new BigDecimal("600");
            default -> throw new BusinessException(
                    "QUOTA_ASSET_UNSUPPORTED",
                    "No LOCAL USD rate for asset: " + asset,
                    HttpStatus.BAD_REQUEST);
        };
    }

    private SpotRow requireSpot(UUID userId) {
        SpotRow row = jdbc.query(
                """
                SELECT id, withdraw_quota_usd, vip_level
                FROM accounts
                WHERE user_id = ? AND account_type = 'SPOT' AND mode = 'LOCAL' AND status = 'ACTIVE'
                LIMIT 1
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    BigDecimal q = rs.getBigDecimal("withdraw_quota_usd");
                    if (q == null || q.signum() <= 0) {
                        q = DEFAULT_QUOTA_USD;
                    }
                    int vip = rs.getInt("vip_level");
                    return new SpotRow((UUID) rs.getObject("id"), q, vip);
                },
                userId);
        if (row == null) {
            throw new BusinessException("ACCOUNT_MISSING", "Spot account missing", HttpStatus.NOT_FOUND);
        }
        return row;
    }

    static String plain(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString();
    }

    private record SpotRow(UUID id, BigDecimal baseQuotaUsd, int vipLevel) {
        BigDecimal effectiveQuotaUsd() {
            return effectiveQuota(baseQuotaUsd, vipLevel);
        }
    }
}
