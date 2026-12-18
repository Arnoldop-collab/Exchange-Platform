package com.exchange.core.account;

import com.exchange.core.common.api.BusinessException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Binance Spot {@code GET /sapi/v1/account/status} (LOCAL).
 *
 * <p>Response payload is {@code { "data": "Normal" }} (or Lock / disabled variants).
 */
@Service
public class AccountStatusService {

    private final JdbcTemplate jdbc;

    public AccountStatusService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Map<String, Object> status(UUID userId) {
        Map<String, Object> row = jdbc.query(
                """
                SELECT a.status AS account_status, a.api_trading_locked, u.status AS user_status
                FROM accounts a
                JOIN users u ON u.id = a.user_id
                WHERE a.user_id = ? AND a.account_type = 'SPOT' AND a.mode = 'LOCAL'
                LIMIT 1
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("accountStatus", rs.getString("account_status"));
                    m.put("apiTradingLocked", rs.getBoolean("api_trading_locked"));
                    m.put("userStatus", rs.getString("user_status"));
                    return m;
                },
                userId);
        if (row == null) {
            throw new BusinessException("ACCOUNT_MISSING", "Spot account missing", HttpStatus.NOT_FOUND);
        }
        String label = "Normal";
        String userStatus = (String) row.get("userStatus");
        String accountStatus = (String) row.get("accountStatus");
        boolean locked = Boolean.TRUE.equals(row.get("apiTradingLocked"));
        if (!"ACTIVE".equalsIgnoreCase(userStatus) || !"ACTIVE".equalsIgnoreCase(accountStatus)) {
            label = "Lock";
        } else if (locked) {
            label = "Lock";
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("data", label);
        return body;
    }
}
