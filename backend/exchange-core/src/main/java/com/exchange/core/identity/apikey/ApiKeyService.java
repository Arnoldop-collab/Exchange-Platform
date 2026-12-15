package com.exchange.core.identity.apikey;

import com.exchange.core.common.api.BusinessException;
import java.security.SecureRandom;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ApiKeyService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final JdbcTemplate jdbc;

    public ApiKeyService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record CreatedApiKey(
            UUID id, String apiKey, String apiSecret, String label, String permissions, String ipAllowlist) {}

    public record ApiKeyView(
            UUID id,
            String apiKey,
            String label,
            String permissions,
            String status,
            String ipAllowlist,
            OffsetDateTime createdAt) {}

    @Transactional
    public CreatedApiKey create(UUID userId, String label, String permissions, String ipAllowlist) {
        assertUserActive(userId);
        String perms = normalizePermissions(permissions);
        String allow = IpAllowlist.normalize(ipAllowlist);
        UUID id = UUID.randomUUID();
        String apiKey = "ex_" + randomHex(16);
        String apiSecret = randomHex(32);
        jdbc.update(
                """
                INSERT INTO api_keys (id, user_id, api_key, api_secret, label, permissions, status, ip_allowlist)
                VALUES (?, ?, ?, ?, ?, ?, 'ACTIVE', ?)
                """,
                id,
                userId,
                apiKey,
                apiSecret,
                label == null ? "" : label.trim(),
                perms,
                allow);
        return new CreatedApiKey(id, apiKey, apiSecret, label == null ? "" : label.trim(), perms, allow);
    }

    public List<ApiKeyView> list(UUID userId) {
        return jdbc.query(
                """
                SELECT id, api_key, label, permissions, status, ip_allowlist, created_at
                FROM api_keys WHERE user_id = ? ORDER BY created_at DESC
                """,
                (rs, i) -> new ApiKeyView(
                        (UUID) rs.getObject("id"),
                        rs.getString("api_key"),
                        rs.getString("label"),
                        rs.getString("permissions"),
                        rs.getString("status"),
                        rs.getString("ip_allowlist") == null ? "" : rs.getString("ip_allowlist"),
                        rs.getObject("created_at", OffsetDateTime.class)),
                userId);
    }

    @Transactional
    public ApiKeyView updateIpAllowlist(UUID userId, UUID keyId, String ipAllowlist) {
        String allow = IpAllowlist.normalize(ipAllowlist);
        int n = jdbc.update(
                """
                UPDATE api_keys SET ip_allowlist = ?
                WHERE id = ? AND user_id = ? AND status = 'ACTIVE'
                """,
                allow,
                keyId,
                userId);
        if (n != 1) {
            throw new BusinessException("API_KEY_NOT_FOUND", "API key not found or revoked", HttpStatus.NOT_FOUND);
        }
        return list(userId).stream()
                .filter(v -> v.id().equals(keyId))
                .findFirst()
                .orElseThrow(() -> new BusinessException("API_KEY_NOT_FOUND", "API key not found", HttpStatus.NOT_FOUND));
    }

    @Transactional
    public void revoke(UUID userId, UUID keyId) {
        int n = jdbc.update(
                """
                UPDATE api_keys SET status = 'REVOKED', revoked_at = NOW()
                WHERE id = ? AND user_id = ? AND status = 'ACTIVE'
                """,
                keyId,
                userId);
        if (n != 1) {
            throw new BusinessException("API_KEY_NOT_FOUND", "API key not found or already revoked", HttpStatus.NOT_FOUND);
        }
    }

    public ApiKeyRecord findActiveByApiKey(String apiKey) {
        return jdbc.query(
                """
                SELECT id, user_id, api_key, api_secret, label, permissions, status, ip_allowlist,
                       created_at, revoked_at, last_used_at
                FROM api_keys WHERE api_key = ? AND status = 'ACTIVE'
                """,
                rs -> rs.next() ? map(rs) : null,
                apiKey);
    }

    public void touchLastUsed(UUID id) {
        jdbc.update("UPDATE api_keys SET last_used_at = NOW() WHERE id = ?", id);
    }

    public Map<String, Object> loadUserEmailAndRoles(UUID userId) {
        String email = jdbc.query(
                "SELECT email FROM users WHERE id = ? AND status = 'ACTIVE'",
                rs -> rs.next() ? rs.getString(1) : null,
                userId);
        if (email == null) {
            throw new BusinessException("USER_INACTIVE", "User inactive", HttpStatus.UNAUTHORIZED);
        }
        List<String> roles = jdbc.query(
                """
                SELECT r.code FROM roles r
                INNER JOIN user_roles ur ON ur.role_id = r.id
                WHERE ur.user_id = ?
                """,
                (rs, i) -> rs.getString(1),
                userId);
        return Map.of("email", email, "roles", roles);
    }

    private void assertUserActive(UUID userId) {
        Integer ok = jdbc.query(
                "SELECT 1 FROM users WHERE id = ? AND status = 'ACTIVE'",
                rs -> rs.next() ? 1 : null,
                userId);
        if (ok == null) {
            throw new BusinessException("USER_INACTIVE", "User inactive", HttpStatus.BAD_REQUEST);
        }
    }

    private static String normalizePermissions(String permissions) {
        if (permissions == null || permissions.isBlank()) {
            return "READ,TRADE";
        }
        String upper = permissions.toUpperCase();
        if (upper.contains("WITHDRAW")) {
            throw new BusinessException(
                    "PERMISSION_DENIED",
                    "WITHDRAW permission is disabled (real withdraw off)",
                    HttpStatus.BAD_REQUEST);
        }
        boolean read = upper.contains("READ");
        boolean trade = upper.contains("TRADE");
        if (!read && !trade) {
            throw new BusinessException("INVALID_PERMISSIONS", "permissions must include READ and/or TRADE", HttpStatus.BAD_REQUEST);
        }
        if (trade) {
            return read ? "READ,TRADE" : "TRADE";
        }
        return "READ";
    }

    private static String randomHex(int bytes) {
        byte[] buf = new byte[bytes];
        RANDOM.nextBytes(buf);
        return HexFormat.of().formatHex(buf);
    }

    private static ApiKeyRecord map(ResultSet rs) throws SQLException {
        String allow = rs.getString("ip_allowlist");
        return new ApiKeyRecord(
                (UUID) rs.getObject("id"),
                (UUID) rs.getObject("user_id"),
                rs.getString("api_key"),
                rs.getString("api_secret"),
                rs.getString("label"),
                rs.getString("permissions"),
                rs.getString("status"),
                allow == null ? "" : allow,
                rs.getObject("created_at", OffsetDateTime.class),
                rs.getObject("revoked_at", OffsetDateTime.class),
                rs.getObject("last_used_at", OffsetDateTime.class));
    }
}
