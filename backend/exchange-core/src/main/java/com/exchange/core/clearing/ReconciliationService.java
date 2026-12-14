package com.exchange.core.clearing;

import java.util.ArrayList;
import java.util.HashMap;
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

    public ReconciliationService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record Finding(String code, String severity, String message, Map<String, Object> details) {}

    public record Report(boolean balanced, int findingCount, List<Finding> findings) {}

    public Report run() {
        List<Finding> findings = new ArrayList<>();
        findings.addAll(checkLedgerTxBalance());
        findings.addAll(checkExecutedQtyVsTrades());
        findings.addAll(checkOpenReservationNonNegative());
        findings.addAll(checkAccountBalanceNonNegative());
        boolean ok = findings.stream().noneMatch(f -> "ERROR".equals(f.severity()));
        return new Report(ok, findings.size(), List.copyOf(findings));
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
