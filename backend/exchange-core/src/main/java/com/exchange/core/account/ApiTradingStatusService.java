package com.exchange.core.account;

import com.exchange.core.common.api.BusinessException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Binance Spot {@code GET /sapi/v1/account/apiTradingStatus} (LOCAL projection).
 */
@Service
public class ApiTradingStatusService {

    /** LOCAL defaults aligned with Binance public examples (trigger thresholds). */
    public static final int THRESHOLD_GCR = 150;
    public static final int THRESHOLD_IFER = 150;
    public static final int THRESHOLD_UFR = 300;

    private final JdbcTemplate jdbc;

    public ApiTradingStatusService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Map<String, Object> status(UUID accountId) {
        LockRow lock = loadLock(accountId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("isLocked", lock.locked());
        out.put("plannedRecoverTime", lock.plannedRecoverEpochMs());
        Map<String, Object> trigger = new LinkedHashMap<>();
        trigger.put("GCR", THRESHOLD_GCR);
        trigger.put("IFER", THRESHOLD_IFER);
        trigger.put("UFR", THRESHOLD_UFR);
        out.put("triggerCondition", trigger);
        out.put("indicators", buildIndicators(accountId));
        out.put("updateTime", System.currentTimeMillis());
        return out;
    }

    /** Reject place/SOR when account API trading is locked. */
    public void assertTradingAllowed(UUID accountId) {
        LockRow lock = loadLock(accountId);
        if (lock.locked()) {
            throw new BusinessException(
                    "API_TRADE_LOCKED",
                    "Account API trading is locked"
                            + (lock.plannedRecoverEpochMs() > 0
                                    ? "; plannedRecoverTime=" + lock.plannedRecoverEpochMs()
                                    : ""),
                    HttpStatus.FORBIDDEN);
        }
    }

    /** LOCAL ops: set/clear trading lock for smoke and risk experiments. */
    public Map<String, Object> setLocked(UUID accountId, boolean locked, Long plannedRecoverTimeMs) {
        OffsetDateTime recover = null;
        if (locked && plannedRecoverTimeMs != null && plannedRecoverTimeMs > 0) {
            recover = OffsetDateTime.ofInstant(Instant.ofEpochMilli(plannedRecoverTimeMs), java.time.ZoneOffset.UTC);
        }
        int n = jdbc.update(
                """
                UPDATE accounts
                SET api_trading_locked = ?,
                    api_trading_recover_at = ?
                WHERE id = ? AND account_type = 'SPOT' AND mode = 'LOCAL'
                """,
                locked,
                recover == null ? null : Timestamp.from(recover.toInstant()),
                accountId);
        if (n < 1) {
            throw new BusinessException("ACCOUNT_MISSING", "Spot account missing", HttpStatus.NOT_FOUND);
        }
        return status(accountId);
    }

    private LockRow loadLock(UUID accountId) {
        return jdbc.query(
                """
                SELECT api_trading_locked, api_trading_recover_at
                FROM accounts
                WHERE id = ? AND account_type = 'SPOT' AND mode = 'LOCAL'
                """,
                rs -> {
                    if (!rs.next()) {
                        throw new BusinessException("ACCOUNT_MISSING", "Spot account missing", HttpStatus.NOT_FOUND);
                    }
                    boolean locked = rs.getBoolean("api_trading_locked");
                    OffsetDateTime recover = rs.getObject("api_trading_recover_at", OffsetDateTime.class);
                    long ms = recover == null ? 0L : recover.toInstant().toEpochMilli();
                    return new LockRow(locked, ms);
                },
                accountId);
    }

    /**
     * LOCAL indicator: per-symbol unfilled open order count vs soft UFR threshold display.
     * Values are observational only; lock is controlled via {@link #setLocked}.
     */
    private Map<String, Object> buildIndicators(UUID accountId) {
        List<Map<String, Object>> rows = jdbc.query(
                """
                SELECT symbol, COUNT(*)::int AS open_cnt
                FROM orders
                WHERE account_id = ?
                  AND status IN ('NEW', 'PARTIALLY_FILLED', 'PENDING_TRIGGER', 'PENDING_NEW')
                GROUP BY symbol
                ORDER BY symbol
                """,
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("symbol", rs.getString("symbol"));
                    m.put("c", rs.getInt("open_cnt"));
                    return m;
                },
                accountId);
        Map<String, Object> indicators = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            String symbol = (String) row.get("symbol");
            int c = (Integer) row.get("c");
            BigDecimal v = BigDecimal.valueOf(c)
                    .divide(BigDecimal.valueOf(Math.max(THRESHOLD_UFR, 1)), 8, RoundingMode.HALF_UP);
            List<Map<String, Object>> list = new ArrayList<>(1);
            Map<String, Object> ufr = new LinkedHashMap<>();
            ufr.put("i", "UFR");
            ufr.put("c", c);
            ufr.put("v", v);
            ufr.put("t", BigDecimal.valueOf(0.99));
            list.add(ufr);
            indicators.put(symbol, list);
        }
        return indicators;
    }

    private record LockRow(boolean locked, long plannedRecoverEpochMs) {}
}
