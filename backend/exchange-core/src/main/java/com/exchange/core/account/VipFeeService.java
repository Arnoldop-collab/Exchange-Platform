package com.exchange.core.account;

import com.exchange.core.common.api.BusinessException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * LOCAL Spot VIP fee schedule projected onto account commission / tradeFee.
 *
 * <p>Discount percents are LOCAL approximations of publicly documented Spot VIP fee
 * reductions — not a claim of Binance internal VIP tables.
 */
@Service
public class VipFeeService {

    public static final int MAX_VIP_LEVEL = 9;

    private final JdbcTemplate jdbc;

    public VipFeeService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public int vipLevel(UUID userId) {
        Integer vip = jdbc.query(
                """
                SELECT vip_level
                FROM accounts
                WHERE user_id = ? AND account_type = 'SPOT' AND mode = 'LOCAL' AND status = 'ACTIVE'
                LIMIT 1
                """,
                rs -> rs.next() ? rs.getInt("vip_level") : null,
                userId);
        if (vip == null) {
            throw new BusinessException("ACCOUNT_MISSING", "Spot account missing", HttpStatus.NOT_FOUND);
        }
        return Math.max(0, Math.min(vip, MAX_VIP_LEVEL));
    }

    /**
     * LOCAL ops: set Spot account VIP level (0–9).
     */
    public Map<String, Object> setVipLevel(UUID userId, int vipLevel) {
        if (vipLevel < 0 || vipLevel > MAX_VIP_LEVEL) {
            throw new BusinessException(
                    "INVALID_VIP_LEVEL",
                    "vipLevel must be between 0 and " + MAX_VIP_LEVEL,
                    HttpStatus.BAD_REQUEST);
        }
        int n = jdbc.update(
                """
                UPDATE accounts
                SET vip_level = ?
                WHERE user_id = ? AND account_type = 'SPOT' AND mode = 'LOCAL' AND status = 'ACTIVE'
                """,
                vipLevel,
                userId);
        if (n < 1) {
            throw new BusinessException("ACCOUNT_MISSING", "Spot account missing", HttpStatus.NOT_FOUND);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("vipLevel", vipLevel);
        out.put("discountPercent", discountPercent(vipLevel));
        return out;
    }

    /** Percent fee reduction applied to symbol base maker/taker bps. */
    public static int discountPercent(int vipLevel) {
        int v = Math.max(0, Math.min(vipLevel, MAX_VIP_LEVEL));
        return switch (v) {
            case 0 -> 0;
            case 1 -> 5;
            case 2 -> 10;
            case 3 -> 15;
            case 4 -> 20;
            case 5 -> 25;
            case 6 -> 30;
            case 7 -> 35;
            case 8 -> 40;
            default -> 50; // VIP 9
        };
    }

    /** Apply VIP discount to base fee bps (never negative). */
    public static int applyDiscount(int baseBps, int vipLevel) {
        int pct = discountPercent(vipLevel);
        if (pct <= 0 || baseBps <= 0) {
            return Math.max(0, baseBps);
        }
        BigDecimal factor = BigDecimal.valueOf(100 - pct)
                .divide(BigDecimal.valueOf(100), 8, RoundingMode.HALF_UP);
        return BigDecimal.valueOf(baseBps)
                .multiply(factor)
                .setScale(0, RoundingMode.HALF_UP)
                .intValue();
    }

    public int effectiveBps(UUID userId, int baseBps) {
        return applyDiscount(baseBps, vipLevel(userId));
    }
}
