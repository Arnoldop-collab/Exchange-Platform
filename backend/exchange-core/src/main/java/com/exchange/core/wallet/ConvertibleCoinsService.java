package com.exchange.core.wallet;

import com.exchange.core.common.api.BusinessException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Binance Spot {@code GET/POST /sapi/v1/capital/contract/convertible-coins} (LOCAL).
 *
 * <p>Stores per-user auto-conversion preferences for USDC/TUSD/USDP. Does not move balances
 * or enable mainnet custody; exchange rates are projected as 1:1.
 */
@Service
public class ConvertibleCoinsService {

    private static final Set<String> ALLOWED = Set.of("USDC", "TUSD", "USDP");

    private final JdbcTemplate jdbc;

    public ConvertibleCoinsService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Binance Spot {@code GET /sapi/v1/capital/contract/convertible-coins}. */
    public Map<String, Object> query(UUID userId) {
        requireSpotAccount(userId);
        List<String> coins = jdbc.query(
                """
                SELECT coin FROM account_convertible_coins
                WHERE user_id = ? AND enabled = TRUE
                ORDER BY coin
                """,
                (rs, i) -> rs.getString("coin"),
                userId);

        Map<String, Object> rates = new LinkedHashMap<>();
        rates.put("USDC", "1");
        rates.put("TUSD", "1");
        rates.put("USDP", "1");

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("convertEnabled", !coins.isEmpty());
        out.put("coins", coins);
        out.put("exchangeRates", rates);
        return out;
    }

    /**
     * Binance Spot {@code POST /sapi/v1/capital/contract/convertible-coins}.
     * {@code coin} must be USDC|TUSD|USDP; {@code enable} turns that coin on/off.
     */
    @Transactional
    public Map<String, Object> switchCoin(UUID userId, String coin, Boolean enable) {
        requireSpotAccount(userId);
        if (coin == null || coin.isBlank()) {
            throw new BusinessException("COIN_REQUIRED", "coin is required", HttpStatus.BAD_REQUEST);
        }
        if (enable == null) {
            throw new BusinessException("ENABLE_REQUIRED", "enable is required", HttpStatus.BAD_REQUEST);
        }
        String c = coin.trim().toUpperCase();
        if (!ALLOWED.contains(c)) {
            throw new BusinessException(
                    "INVALID_COIN", "coin must be USDC, USDP or TUSD", HttpStatus.BAD_REQUEST);
        }
        if (enable) {
            jdbc.update(
                    """
                    INSERT INTO account_convertible_coins (user_id, coin, enabled, updated_at)
                    VALUES (?, ?, TRUE, NOW())
                    ON CONFLICT (user_id, coin) DO UPDATE
                    SET enabled = TRUE, updated_at = NOW()
                    """,
                    userId,
                    c);
        } else {
            jdbc.update(
                    """
                    INSERT INTO account_convertible_coins (user_id, coin, enabled, updated_at)
                    VALUES (?, ?, FALSE, NOW())
                    ON CONFLICT (user_id, coin) DO UPDATE
                    SET enabled = FALSE, updated_at = NOW()
                    """,
                    userId,
                    c);
        }
        return Map.of();
    }

    private void requireSpotAccount(UUID userId) {
        Integer ok = jdbc.query(
                """
                SELECT 1 FROM accounts
                WHERE user_id = ? AND account_type = 'SPOT' AND mode = 'LOCAL' AND status = 'ACTIVE'
                LIMIT 1
                """,
                rs -> rs.next() ? 1 : null,
                userId);
        if (ok == null) {
            throw new BusinessException("ACCOUNT_MISSING", "Spot account missing", HttpStatus.NOT_FOUND);
        }
    }
}
