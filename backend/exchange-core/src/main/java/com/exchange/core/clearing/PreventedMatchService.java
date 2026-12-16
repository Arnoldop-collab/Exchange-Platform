package com.exchange.core.clearing;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Query service for Binance Spot {@code GET /api/v3/myPreventedMatches}. */
@Service
public class PreventedMatchService {

    private final JdbcTemplate jdbc;

    public PreventedMatchService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record Query(
            String symbol, Long preventedMatchId, Long startTime, Long endTime, Long fromId, int limit) {}

    public List<PreventedMatchView> list(UUID accountId, Query q) {
        int limit = Math.min(Math.max(q.limit() <= 0 ? 500 : q.limit(), 1), 1000);
        StringBuilder sql = new StringBuilder(
                """
                SELECT id, symbol, taker_order_id, maker_order_id, price,
                       taker_prevented_qty, maker_prevented_qty, self_trade_prevention_mode, created_at
                FROM prevented_matches
                WHERE account_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(accountId);
        if (q.symbol() != null && !q.symbol().isBlank()) {
            sql.append(" AND symbol = ?");
            args.add(q.symbol().trim().toUpperCase());
        }
        if (q.preventedMatchId() != null) {
            sql.append(" AND id = ?");
            args.add(q.preventedMatchId());
        }
        if (q.fromId() != null) {
            sql.append(" AND id >= ?");
            args.add(q.fromId());
        }
        if (q.startTime() != null) {
            sql.append(" AND created_at >= ?");
            args.add(OffsetDateTime.ofInstant(
                    java.time.Instant.ofEpochMilli(q.startTime()), java.time.ZoneOffset.UTC));
        }
        if (q.endTime() != null) {
            sql.append(" AND created_at <= ?");
            args.add(OffsetDateTime.ofInstant(
                    java.time.Instant.ofEpochMilli(q.endTime()), java.time.ZoneOffset.UTC));
        }
        sql.append(" ORDER BY id ASC LIMIT ?");
        args.add(limit);
        return jdbc.query(
                sql.toString(),
                (rs, i) -> {
                    OffsetDateTime created = rs.getObject("created_at", OffsetDateTime.class);
                    long id = rs.getLong("id");
                    return new PreventedMatchView(
                            id,
                            rs.getString("symbol"),
                            rs.getLong("taker_order_id"),
                            rs.getLong("maker_order_id"),
                            id,
                            rs.getString("self_trade_prevention_mode"),
                            PreventedMatchView.plain(rs.getBigDecimal("price")),
                            PreventedMatchView.plain(rs.getBigDecimal("taker_prevented_qty")),
                            PreventedMatchView.plain(rs.getBigDecimal("maker_prevented_qty")),
                            created == null ? 0L : created.toInstant().toEpochMilli());
                },
                args.toArray());
    }
}
