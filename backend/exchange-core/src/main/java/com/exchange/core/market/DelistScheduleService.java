package com.exchange.core.market;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.order.service.OrderService;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Binance Spot {@code GET /sapi/v1/spot/delist-schedule} (LOCAL).
 *
 * <p>When {@code delistTime} is due: set {@code symbols.status=BREAK} and cancel open orders.
 */
@Service
public class DelistScheduleService {

    private final JdbcTemplate jdbc;
    private final OrderService orderService;

    public DelistScheduleService(JdbcTemplate jdbc, @Lazy OrderService orderService) {
        this.jdbc = jdbc;
        this.orderService = orderService;
    }

    /** Apply due schedules then return Binance-shaped list. */
    public List<Map<String, Object>> list() {
        applyDue();
        return loadAll();
    }

    /**
     * LOCAL ops: restore a delisted symbol to {@code TRADING}.
     * Does not delete historical delist schedule rows.
     */
    @Transactional
    public Map<String, Object> relist(String symbol) {
        if (symbol == null || symbol.isBlank()) {
            throw new BusinessException("SYMBOL_REQUIRED", "symbol is required", HttpStatus.BAD_REQUEST);
        }
        String sym = symbol.trim().toUpperCase();
        int n = jdbc.update(
                """
                UPDATE symbols
                SET status = 'TRADING'
                WHERE symbol = ? AND status <> 'TRADING'
                """,
                sym);
        if (n < 1) {
            Integer exists = jdbc.query(
                    "SELECT 1 FROM symbols WHERE symbol = ?",
                    rs -> rs.next() ? 1 : null,
                    sym);
            if (exists == null) {
                throw new BusinessException("SYMBOL_NOT_FOUND", "Unknown symbol: " + sym, HttpStatus.BAD_REQUEST);
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("symbol", sym);
        out.put("status", "TRADING");
        return out;
    }

    /**
     * LOCAL ops: schedule symbols for delist.
     *
     * @param delistTimeMs epoch millis; if already due, applied immediately
     */
    @Transactional
    public Map<String, Object> schedule(long delistTimeMs, List<String> symbols) {
        if (delistTimeMs <= 0) {
            throw new BusinessException("INVALID_DELIST_TIME", "delistTime must be positive", HttpStatus.BAD_REQUEST);
        }
        if (symbols == null || symbols.isEmpty()) {
            throw new BusinessException("SYMBOLS_REQUIRED", "symbols is required", HttpStatus.BAD_REQUEST);
        }
        List<String> normalized = new ArrayList<>();
        for (String s : symbols) {
            if (s == null || s.isBlank()) {
                continue;
            }
            String sym = s.trim().toUpperCase();
            Integer ok = jdbc.query(
                    "SELECT 1 FROM symbols WHERE symbol = ?",
                    rs -> rs.next() ? 1 : null,
                    sym);
            if (ok == null) {
                throw new BusinessException("SYMBOL_NOT_FOUND", "Unknown symbol: " + sym, HttpStatus.BAD_REQUEST);
            }
            if (!normalized.contains(sym)) {
                normalized.add(sym);
            }
        }
        if (normalized.isEmpty()) {
            throw new BusinessException("SYMBOLS_REQUIRED", "symbols is required", HttpStatus.BAD_REQUEST);
        }

        UUID id = UUID.randomUUID();
        jdbc.update(
                """
                INSERT INTO spot_delist_schedules (id, delist_time_ms, applied)
                VALUES (?, ?, FALSE)
                """,
                id,
                delistTimeMs);
        for (String sym : normalized) {
            jdbc.update(
                    """
                    INSERT INTO spot_delist_schedule_symbols (schedule_id, symbol)
                    VALUES (?, ?)
                    """,
                    id,
                    sym);
        }

        if (delistTimeMs <= System.currentTimeMillis()) {
            applyOne(id, normalized);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", id.toString());
        out.put("delistTime", delistTimeMs);
        out.put("symbols", normalized);
        out.put("applied", delistTimeMs <= System.currentTimeMillis());
        return out;
    }

    @Transactional
    public void applyDue() {
        long now = System.currentTimeMillis();
        List<UUID> due = jdbc.query(
                """
                SELECT id FROM spot_delist_schedules
                WHERE applied = FALSE AND delist_time_ms <= ?
                ORDER BY delist_time_ms
                """,
                (rs, i) -> (UUID) rs.getObject(1),
                now);
        for (UUID scheduleId : due) {
            List<String> symbols = jdbc.query(
                    "SELECT symbol FROM spot_delist_schedule_symbols WHERE schedule_id = ? ORDER BY symbol",
                    (rs, i) -> rs.getString(1),
                    scheduleId);
            applyOne(scheduleId, symbols);
        }
    }

    private void applyOne(UUID scheduleId, List<String> symbols) {
        for (String symbol : symbols) {
            jdbc.update("UPDATE symbols SET status = 'BREAK' WHERE symbol = ?", symbol);
            cancelOpenForSymbol(symbol);
        }
        jdbc.update("UPDATE spot_delist_schedules SET applied = TRUE WHERE id = ?", scheduleId);
    }

    private void cancelOpenForSymbol(String symbol) {
        List<Map<String, Object>> accounts = jdbc.query(
                """
                SELECT DISTINCT o.account_id, a.user_id
                FROM orders o
                JOIN accounts a ON a.id = o.account_id
                WHERE o.symbol = ?
                  AND o.status IN ('PENDING_NEW', 'PENDING_TRIGGER', 'NEW', 'PARTIALLY_FILLED')
                """,
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("accountId", (UUID) rs.getObject("account_id"));
                    m.put("userId", (UUID) rs.getObject("user_id"));
                    return m;
                },
                symbol);
        for (Map<String, Object> row : accounts) {
            orderService.cancelOpenOrders(
                    (UUID) row.get("userId"), (UUID) row.get("accountId"), symbol, null, null);
        }
    }

    private List<Map<String, Object>> loadAll() {
        List<Map<String, Object>> schedules = jdbc.query(
                """
                SELECT id, delist_time_ms
                FROM spot_delist_schedules
                ORDER BY delist_time_ms ASC
                """,
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", (UUID) rs.getObject("id"));
                    m.put("delistTime", rs.getLong("delist_time_ms"));
                    return m;
                });
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> s : schedules) {
            UUID id = (UUID) s.get("id");
            List<String> symbols = jdbc.query(
                    "SELECT symbol FROM spot_delist_schedule_symbols WHERE schedule_id = ? ORDER BY symbol",
                    (rs, i) -> rs.getString(1),
                    id);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("delistTime", s.get("delistTime"));
            row.put("symbols", symbols);
            out.add(row);
        }
        return out;
    }
}
