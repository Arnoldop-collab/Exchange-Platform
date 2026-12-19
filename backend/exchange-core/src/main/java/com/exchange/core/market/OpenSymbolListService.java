package com.exchange.core.market;

import com.exchange.core.common.api.BusinessException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Binance Spot {@code GET /sapi/v1/spot/open-symbol-list} (LOCAL).
 *
 * <p>When {@code openTime} is due: set {@code symbols.status=TRADING}. Scheduling sets
 * {@code PRE_TRADING} so orders remain gated until open.
 */
@Service
public class OpenSymbolListService {

    private final JdbcTemplate jdbc;

    public OpenSymbolListService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Apply due schedules then return Binance-shaped pending open list. */
    public List<Map<String, Object>> list() {
        applyDue();
        return loadPending();
    }

    /**
     * LOCAL ops: schedule symbols to open for trading.
     *
     * @param openTimeMs epoch millis; if already due, applied immediately
     */
    @Transactional
    public Map<String, Object> schedule(long openTimeMs, List<String> symbols) {
        if (openTimeMs <= 0) {
            throw new BusinessException("INVALID_OPEN_TIME", "openTime must be positive", HttpStatus.BAD_REQUEST);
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
                INSERT INTO spot_open_schedules (id, open_time_ms, applied)
                VALUES (?, ?, FALSE)
                """,
                id,
                openTimeMs);
        for (String sym : normalized) {
            jdbc.update(
                    """
                    INSERT INTO spot_open_schedule_symbols (schedule_id, symbol)
                    VALUES (?, ?)
                    """,
                    id,
                    sym);
            // Gate trading until openTime applies (including symbols that were already TRADING).
            jdbc.update("UPDATE symbols SET status = 'PRE_TRADING' WHERE symbol = ?", sym);
        }

        boolean due = openTimeMs <= System.currentTimeMillis();
        if (due) {
            applyOne(id, normalized);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", id.toString());
        out.put("openTime", openTimeMs);
        out.put("symbols", normalized);
        out.put("applied", due);
        return out;
    }

    @Transactional
    public void applyDue() {
        long now = System.currentTimeMillis();
        List<UUID> due = jdbc.query(
                """
                SELECT id FROM spot_open_schedules
                WHERE applied = FALSE AND open_time_ms <= ?
                ORDER BY open_time_ms
                """,
                (rs, i) -> (UUID) rs.getObject(1),
                now);
        for (UUID scheduleId : due) {
            List<String> symbols = jdbc.query(
                    "SELECT symbol FROM spot_open_schedule_symbols WHERE schedule_id = ? ORDER BY symbol",
                    (rs, i) -> rs.getString(1),
                    scheduleId);
            applyOne(scheduleId, symbols);
        }
    }

    private void applyOne(UUID scheduleId, List<String> symbols) {
        for (String symbol : symbols) {
            jdbc.update("UPDATE symbols SET status = 'TRADING' WHERE symbol = ?", symbol);
        }
        jdbc.update("UPDATE spot_open_schedules SET applied = TRUE WHERE id = ?", scheduleId);
    }

    /** Pending (not yet opened) schedules only — matches Binance "scheduled to be opened". */
    private List<Map<String, Object>> loadPending() {
        List<Map<String, Object>> schedules = jdbc.query(
                """
                SELECT id, open_time_ms
                FROM spot_open_schedules
                WHERE applied = FALSE
                ORDER BY open_time_ms ASC
                """,
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", (UUID) rs.getObject("id"));
                    m.put("openTime", rs.getLong("open_time_ms"));
                    return m;
                });
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> s : schedules) {
            UUID id = (UUID) s.get("id");
            List<String> symbols = jdbc.query(
                    "SELECT symbol FROM spot_open_schedule_symbols WHERE schedule_id = ? ORDER BY symbol",
                    (rs, i) -> rs.getString(1),
                    id);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("openTime", s.get("openTime"));
            row.put("symbols", symbols);
            out.add(row);
        }
        return out;
    }
}
