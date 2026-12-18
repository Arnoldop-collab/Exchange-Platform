package com.exchange.core.account;

import com.exchange.core.common.api.BusinessException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Binance Spot {@code GET|POST /sapi/v1/bnbBurn} (LOCAL preference store).
 *
 * <p>Does not change trade settlement fee asset; commission discount is projected separately.
 */
@Service
public class BnbBurnService {

    private final JdbcTemplate jdbc;

    public BnbBurnService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Map<String, Object> status(UUID userId) {
        return load(requireSpotAccount(userId));
    }

    /**
     * Toggle preference. At least one of {@code spotBNBBurn} / {@code interestBNBBurn} must be present
     * (Binance public semantics).
     */
    public Map<String, Object> toggle(UUID userId, Boolean spotBNBBurn, Boolean interestBNBBurn) {
        if (spotBNBBurn == null && interestBNBBurn == null) {
            throw new BusinessException(
                    "PARAM_REQUIRED",
                    "spotBNBBurn or interestBNBBurn is required",
                    HttpStatus.BAD_REQUEST);
        }
        UUID accountId = requireSpotAccount(userId);
        if (spotBNBBurn != null) {
            int n = jdbc.update(
                    """
                    UPDATE accounts
                    SET spot_bnb_burn = ?
                    WHERE id = ? AND account_type = 'SPOT' AND mode = 'LOCAL'
                    """,
                    spotBNBBurn,
                    accountId);
            if (n < 1) {
                throw new BusinessException("ACCOUNT_MISSING", "Spot account missing", HttpStatus.NOT_FOUND);
            }
        }
        if (interestBNBBurn != null) {
            int n = jdbc.update(
                    """
                    UPDATE accounts
                    SET interest_bnb_burn = ?
                    WHERE id = ? AND account_type = 'SPOT' AND mode = 'LOCAL'
                    """,
                    interestBNBBurn,
                    accountId);
            if (n < 1) {
                throw new BusinessException("ACCOUNT_MISSING", "Spot account missing", HttpStatus.NOT_FOUND);
            }
        }
        return load(accountId);
    }

    /** Spot fee BNB preference for commission discount projection. */
    public boolean isSpotBnbBurn(UUID userId) {
        Boolean v = jdbc.query(
                """
                SELECT spot_bnb_burn
                FROM accounts
                WHERE user_id = ? AND account_type = 'SPOT' AND mode = 'LOCAL' AND status = 'ACTIVE'
                LIMIT 1
                """,
                rs -> rs.next() ? rs.getBoolean("spot_bnb_burn") : null,
                userId);
        return Boolean.TRUE.equals(v);
    }

    private Map<String, Object> load(UUID accountId) {
        return jdbc.query(
                """
                SELECT spot_bnb_burn, interest_bnb_burn
                FROM accounts
                WHERE id = ? AND account_type = 'SPOT' AND mode = 'LOCAL'
                """,
                rs -> {
                    if (!rs.next()) {
                        throw new BusinessException("ACCOUNT_MISSING", "Spot account missing", HttpStatus.NOT_FOUND);
                    }
                    Map<String, Object> body = new LinkedHashMap<>();
                    body.put("spotBNBBurn", rs.getBoolean("spot_bnb_burn"));
                    body.put("interestBNBBurn", rs.getBoolean("interest_bnb_burn"));
                    return body;
                },
                accountId);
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
