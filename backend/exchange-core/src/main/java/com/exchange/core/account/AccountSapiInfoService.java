package com.exchange.core.account;

import com.exchange.core.common.api.BusinessException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Binance Spot {@code GET /sapi/v1/account/info} (LOCAL projection).
 *
 * <p>Margin / futures / options remain disabled in LOCAL Spot mode.
 */
@Service
public class AccountSapiInfoService {

    private final JdbcTemplate jdbc;

    public AccountSapiInfoService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Map<String, Object> info(UUID userId) {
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
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("vipLevel", vip);
        body.put("isMarginEnabled", false);
        body.put("isFutureEnabled", false);
        body.put("isOptionsEnabled", false);
        body.put("isPortfolioMarginRetailEnabled", false);
        return body;
    }
}
