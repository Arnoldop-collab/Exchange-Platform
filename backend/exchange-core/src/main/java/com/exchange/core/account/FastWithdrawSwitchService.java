package com.exchange.core.account;

import com.exchange.core.common.api.BusinessException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Binance Spot {@code POST /sapi/v1/account/enableFastWithdrawSwitch} /
 * {@code disableFastWithdrawSwitch} (LOCAL preference store).
 *
 * <p>Does not enable mainnet custody or on-chain signing. When enabled, LOCAL withdraw/apply
 * projects internal-style transfer (transferType=1, zero fee) for whitelist addresses.
 */
@Service
public class FastWithdrawSwitchService {

    private final JdbcTemplate jdbc;

    public FastWithdrawSwitchService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Map<String, Object> status(UUID userId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("fastWithdrawEnabled", isEnabled(userId));
        return body;
    }

    public Map<String, Object> enable(UUID userId) {
        setEnabled(userId, true);
        return Map.of();
    }

    public Map<String, Object> disable(UUID userId) {
        setEnabled(userId, false);
        return Map.of();
    }

    public boolean isEnabled(UUID userId) {
        Boolean v = jdbc.query(
                """
                SELECT fast_withdraw_enabled
                FROM accounts
                WHERE user_id = ? AND account_type = 'SPOT' AND mode = 'LOCAL' AND status = 'ACTIVE'
                LIMIT 1
                """,
                rs -> rs.next() ? rs.getBoolean("fast_withdraw_enabled") : null,
                userId);
        return Boolean.TRUE.equals(v);
    }

    private void setEnabled(UUID userId, boolean enabled) {
        UUID accountId = requireSpotAccount(userId);
        int n = jdbc.update(
                """
                UPDATE accounts
                SET fast_withdraw_enabled = ?
                WHERE id = ? AND account_type = 'SPOT' AND mode = 'LOCAL'
                """,
                enabled,
                accountId);
        if (n < 1) {
            throw new BusinessException("ACCOUNT_MISSING", "Spot account missing", HttpStatus.NOT_FOUND);
        }
    }

    private UUID requireSpotAccount(UUID userId) {
        UUID accountId = jdbc.query(
                """
                SELECT id FROM accounts
                WHERE user_id = ? AND account_type = 'SPOT' AND mode = 'LOCAL' AND status = 'ACTIVE'
                LIMIT 1
                """,
                rs -> rs.next() ? (UUID) rs.getObject(1) : null,
                userId);
        if (accountId == null) {
            throw new BusinessException("ACCOUNT_MISSING", "Spot account missing", HttpStatus.NOT_FOUND);
        }
        return accountId;
    }
}
