package com.exchange.core.clearing;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Read-only financial reconciliation checks (ARCH-009-FI). Never mutates balances.
 */
@Service
public class ReconciliationService {

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public ReconciliationService(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    public record Finding(String code, String severity, String message, Map<String, Object> details) {}

    public record Report(boolean balanced, int findingCount, List<Finding> findings) {}

    public record StoredRun(
            long id, boolean balanced, int findingCount, String triggerSource, OffsetDateTime createdAt) {}

    public Report run() {
        List<Finding> findings = new ArrayList<>();
        findings.addAll(checkLedgerTxBalance());
        findings.addAll(checkExecutedQtyVsTrades());
        findings.addAll(checkOpenReservationNonNegative());
        findings.addAll(checkAccountBalanceNonNegative());
        boolean ok = findings.stream().noneMatch(f -> "ERROR".equals(f.severity()));
        return new Report(ok, findings.size(), List.copyOf(findings));
    }

    /** Run checks and append a row to {@code reconciliation_runs}. */
    public Report runAndPersist(String triggerSource) {
        Report report = run();
        String json;
        try {
            json = objectMapper.writeValueAsString(report.findings());
        } catch (JsonProcessingException e) {
            json = "[]";
        }
        String source = triggerSource == null || triggerSource.isBlank() ? "MANUAL" : triggerSource.trim();
        jdbc.update(
                """
                INSERT INTO reconciliation_runs (balanced, finding_count, trigger_source, findings_json)
                VALUES (?, ?, ?, ?)
                """,
                report.balanced(),
                report.findingCount(),
                source,
                json);
        return report;
    }

    public Map<String, Object> latest() {
        return jdbc.query(
                """
                SELECT id, balanced, finding_count, trigger_source, created_at
                FROM reconciliation_runs
                ORDER BY id DESC
                LIMIT 1
                """,
                rs -> {
                    if (!rs.next()) {
                        Map<String, Object> empty = new LinkedHashMap<>();
                        empty.put("available", false);
                        return empty;
                    }
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("available", true);
                    m.put("id", rs.getLong("id"));
                    m.put("balanced", rs.getBoolean("balanced"));
                    m.put("findingCount", rs.getInt("finding_count"));
                    m.put("triggerSource", rs.getString("trigger_source"));
                    OffsetDateTime created = rs.getObject("created_at", OffsetDateTime.class);
                    m.put("createdAt", created == null ? null : created.toInstant().toEpochMilli());
                    return m;
                });
    }

    private List<Finding> checkLedgerTxBalance() {
        List<Finding> out = new ArrayList<>();
        List<Map<String, Object>> rows = jdbc.queryForList(
                """
                SELECT t.id AS tx_id, t.idempotency_key,
                       COALESCE(SUM(e.debit),0) AS debit_sum,
                       COALESCE(SUM(e.credit),0) AS credit_sum
                FROM ledger_transactions t
                LEFT JOIN ledger_entries e ON e.tx_id = t.id
                GROUP BY t.id, t.idempotency_key
                HAVING COALESCE(SUM(e.debit),0) <> COALESCE(SUM(e.credit),0)
                LIMIT 100
                """);
        for (Map<String, Object> row : rows) {
            out.add(new Finding(
                    "LEDGER_TX_UNBALANCED",
                    "ERROR",
                    "Ledger transaction is not double-entry balanced",
                    Map.copyOf(row)));
        }
        return out;
    }

    private List<Finding> checkExecutedQtyVsTrades() {
        List<Finding> out = new ArrayList<>();
        List<Map<String, Object>> rows = jdbc.queryForList(
                """
                SELECT o.id AS order_id, o.executed_qty,
                       COALESCE((
                         SELECT SUM(t.qty) FROM trades t
                         WHERE t.maker_order_id = o.id OR t.taker_order_id = o.id
                       ), 0) AS trade_qty
                FROM orders o
                WHERE o.executed_qty <> COALESCE((
                         SELECT SUM(t.qty) FROM trades t
                         WHERE t.maker_order_id = o.id OR t.taker_order_id = o.id
                       ), 0)
                LIMIT 100
                """);
        for (Map<String, Object> row : rows) {
            out.add(new Finding(
                    "ORDER_TRADE_QTY_MISMATCH",
                    "ERROR",
                    "Order executedQty does not equal sum of trade qty",
                    Map.copyOf(row)));
        }
        return out;
    }

    private List<Finding> checkOpenReservationNonNegative() {
        List<Finding> out = new ArrayList<>();
        Integer bad = jdbc.query(
                "SELECT COUNT(*) FROM balance_reservations WHERE remaining < 0",
                rs -> rs.next() ? rs.getInt(1) : 0);
        if (bad != null && bad > 0) {
            Map<String, Object> details = new HashMap<>();
            details.put("count", bad);
            out.add(new Finding(
                    "RESERVATION_NEGATIVE",
                    "ERROR",
                    "Found reservations with negative remaining",
                    details));
        }
        return out;
    }

    private List<Finding> checkAccountBalanceNonNegative() {
        List<Finding> out = new ArrayList<>();
        List<Map<String, Object>> rows = jdbc.queryForList(
                """
                SELECT account_id, asset_code, available, frozen
                FROM account_balances
                WHERE available < 0 OR frozen < 0
                LIMIT 100
                """);
        for (Map<String, Object> row : rows) {
            out.add(new Finding(
                    "BALANCE_NEGATIVE",
                    "ERROR",
                    "Account balance projection is negative",
                    Map.copyOf(row)));
        }
        return out;
    }
}
