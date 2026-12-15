package com.exchange.core.admin;

import com.exchange.core.common.api.BusinessException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminQueryService {

    private final JdbcTemplate jdbc;

    public AdminQueryService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Map<String, Object>> auditLogs(String action, int limit) {
        int capped = Math.min(Math.max(limit, 1), 500);
        if (action != null && !action.isBlank()) {
            return jdbc.query(
                    """
                    SELECT id, actor_id, action, resource, ip, result, detail, created_at
                    FROM audit_logs
                    WHERE action = ?
                    ORDER BY id DESC
                    LIMIT ?
                    """,
                    (rs, i) -> mapAudit(rs),
                    action.trim().toUpperCase(),
                    capped);
        }
        return jdbc.query(
                """
                SELECT id, actor_id, action, resource, ip, result, detail, created_at
                FROM audit_logs
                ORDER BY id DESC
                LIMIT ?
                """,
                (rs, i) -> mapAudit(rs),
                capped);
    }

    public List<Map<String, Object>> users(int limit) {
        int capped = Math.min(Math.max(limit, 1), 200);
        return jdbc.query(
                """
                SELECT u.id, u.email, u.display_name, u.status, u.created_at,
                       COALESCE(string_agg(r.code, ',' ORDER BY r.code), '') AS roles
                FROM users u
                LEFT JOIN user_roles ur ON ur.user_id = u.id
                LEFT JOIN roles r ON r.id = ur.role_id
                GROUP BY u.id, u.email, u.display_name, u.status, u.created_at
                ORDER BY u.created_at DESC
                LIMIT ?
                """,
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("userId", rs.getObject("id"));
                    m.put("email", rs.getString("email"));
                    m.put("displayName", rs.getString("display_name"));
                    m.put("status", rs.getString("status"));
                    m.put("roles", splitRoles(rs.getString("roles")));
                    m.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
                    return m;
                },
                capped);
    }

    public List<Map<String, Object>> orders(String symbol, String status, int limit) {
        int capped = Math.min(Math.max(limit, 1), 200);
        StringBuilder sql = new StringBuilder(
                """
                SELECT id, client_order_id, account_id, symbol, side, ord_type, tif,
                       price, orig_qty, executed_qty, cum_quote, status, mode, created_at, updated_at
                FROM orders
                WHERE 1=1
                """);
        List<Object> args = new ArrayList<>();
        if (symbol != null && !symbol.isBlank()) {
            sql.append(" AND symbol = ?");
            args.add(symbol.trim().toUpperCase());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        sql.append(" ORDER BY id DESC LIMIT ?");
        args.add(capped);
        return jdbc.query(
                sql.toString(),
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("orderId", rs.getLong("id"));
                    m.put("clientOrderId", rs.getString("client_order_id"));
                    m.put("accountId", rs.getObject("account_id"));
                    m.put("symbol", rs.getString("symbol"));
                    m.put("side", rs.getString("side"));
                    m.put("type", rs.getString("ord_type"));
                    m.put("tif", rs.getString("tif"));
                    m.put("price", rs.getBigDecimal("price"));
                    m.put("origQty", rs.getBigDecimal("orig_qty"));
                    m.put("executedQty", rs.getBigDecimal("executed_qty"));
                    m.put("cumQuote", rs.getBigDecimal("cum_quote"));
                    m.put("status", rs.getString("status"));
                    m.put("mode", rs.getString("mode"));
                    m.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
                    m.put("updatedAt", rs.getObject("updated_at", OffsetDateTime.class));
                    return m;
                },
                args.toArray());
    }

    @Transactional
    public Map<String, Object> updateUserStatus(UUID actorId, UUID userId, String status) {
        String st = status == null ? "" : status.trim().toUpperCase();
        if (!st.equals("ACTIVE") && !st.equals("DISABLED")) {
            throw new BusinessException("INVALID_STATUS", "status must be ACTIVE or DISABLED", HttpStatus.BAD_REQUEST);
        }
        if (userId.equals(actorId) && st.equals("DISABLED")) {
            throw new BusinessException("CANNOT_DISABLE_SELF", "Cannot disable own account", HttpStatus.BAD_REQUEST);
        }
        int n = jdbc.update("UPDATE users SET status = ?, updated_at = NOW() WHERE id = ?", st, userId);
        if (n != 1) {
            throw new BusinessException("USER_NOT_FOUND", "User not found", HttpStatus.NOT_FOUND);
        }
        jdbc.update(
                "INSERT INTO audit_logs(actor_id, action, resource, result, detail) VALUES (?,?,?,?,?)",
                actorId,
                "ADMIN_USER_STATUS",
                "users/" + userId,
                "SUCCESS",
                "status=" + st);
        return Map.of("userId", userId, "status", st);
    }

    private static Map<String, Object> mapAudit(java.sql.ResultSet rs) throws java.sql.SQLException {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", rs.getLong("id"));
        m.put("actorId", rs.getObject("actor_id"));
        m.put("action", rs.getString("action"));
        m.put("resource", rs.getString("resource"));
        m.put("ip", rs.getString("ip"));
        m.put("result", rs.getString("result"));
        m.put("detail", rs.getString("detail"));
        m.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
        return m;
    }

    private static List<String> splitRoles(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return List.of(raw.split(","));
    }
}
