package com.exchange.core.identity.mfa;

import com.exchange.core.common.api.BusinessException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MfaService {

    private static final String ISSUER = "ExchangePlatform";
    private static final int BACKUP_CODE_COUNT = 8;

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;

    public MfaService(JdbcTemplate jdbc, PasswordEncoder passwordEncoder) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
    }

    public boolean isEnabled(UUID userId) {
        Boolean enabled = jdbc.query(
                "SELECT enabled FROM user_mfa WHERE user_id = ?",
                rs -> rs.next() ? rs.getBoolean(1) : null,
                userId);
        return Boolean.TRUE.equals(enabled);
    }

    @Transactional
    public void assertTotpIfEnabled(UUID userId, String totpCode) {
        Map<String, Object> row = load(userId);
        if (row == null || !Boolean.TRUE.equals(row.get("enabled"))) {
            return;
        }
        if (totpCode == null || totpCode.isBlank()) {
            throw new BusinessException("MFA_REQUIRED", "TOTP or backup code required", HttpStatus.UNAUTHORIZED);
        }
        String code = totpCode.trim();
        String secret = (String) row.get("totp_secret");
        if (code.matches("\\d{6}") && Totp.verify(secret, code, System.currentTimeMillis())) {
            return;
        }
        if (consumeBackupCode(userId, code)) {
            return;
        }
        throw new BusinessException("INVALID_MFA_CODE", "Invalid TOTP or backup code", HttpStatus.UNAUTHORIZED);
    }

    @Transactional
    public Map<String, Object> setup(UUID userId, String email) {
        if (isEnabled(userId)) {
            throw new BusinessException("MFA_ALREADY_ENABLED", "Disable MFA before re-setup", HttpStatus.CONFLICT);
        }
        String secret = Totp.generateSecret();
        int updated = jdbc.update(
                """
                UPDATE user_mfa SET totp_secret = ?, enabled = FALSE, enabled_at = NULL, updated_at = NOW()
                WHERE user_id = ?
                """,
                secret,
                userId);
        if (updated == 0) {
            jdbc.update(
                    """
                    INSERT INTO user_mfa (user_id, totp_secret, enabled)
                    VALUES (?, ?, FALSE)
                    """,
                    userId,
                    secret);
        }
        jdbc.update(
                "INSERT INTO audit_logs(actor_id, action, resource, result) VALUES (?,?,?,?)",
                userId,
                "MFA_SETUP",
                "users/" + userId + "/mfa",
                "SUCCESS");
        return Map.of(
                "secret", secret,
                "otpauthUri", Totp.otpAuthUri(ISSUER, email, secret),
                "enabled", false);
    }

    @Transactional
    public Map<String, Object> enable(UUID userId, String totpCode) {
        Map<String, Object> row = load(userId);
        if (row == null) {
            throw new BusinessException("MFA_NOT_SETUP", "Call MFA setup first", HttpStatus.BAD_REQUEST);
        }
        if (Boolean.TRUE.equals(row.get("enabled"))) {
            throw new BusinessException("MFA_ALREADY_ENABLED", "MFA already enabled", HttpStatus.CONFLICT);
        }
        String secret = (String) row.get("totp_secret");
        if (!Totp.verify(secret, totpCode == null ? "" : totpCode.trim(), System.currentTimeMillis())) {
            throw new BusinessException("INVALID_MFA_CODE", "Invalid TOTP code", HttpStatus.UNAUTHORIZED);
        }
        jdbc.update(
                """
                UPDATE user_mfa SET enabled = TRUE, enabled_at = NOW(), updated_at = NOW()
                WHERE user_id = ?
                """,
                userId);
        List<String> backupCodes = replaceBackupCodes(userId);
        jdbc.update(
                "INSERT INTO audit_logs(actor_id, action, resource, result) VALUES (?,?,?,?)",
                userId,
                "MFA_ENABLE",
                "users/" + userId + "/mfa",
                "SUCCESS");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("enabled", true);
        out.put("backupCodes", backupCodes);
        out.put(
                "hint",
                "Store backup codes offline; each code works once. They are not shown again.");
        return out;
    }

    @Transactional
    public void disable(UUID userId, String totpCode) {
        Map<String, Object> row = load(userId);
        if (row == null || !Boolean.TRUE.equals(row.get("enabled"))) {
            throw new BusinessException("MFA_NOT_ENABLED", "MFA is not enabled", HttpStatus.BAD_REQUEST);
        }
        String secret = (String) row.get("totp_secret");
        String code = totpCode == null ? "" : totpCode.trim();
        boolean ok = code.matches("\\d{6}") && Totp.verify(secret, code, System.currentTimeMillis());
        if (!ok) {
            ok = consumeBackupCode(userId, code);
        }
        if (!ok) {
            throw new BusinessException("INVALID_MFA_CODE", "Invalid TOTP or backup code", HttpStatus.UNAUTHORIZED);
        }
        jdbc.update("DELETE FROM user_mfa_backup_codes WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM user_mfa WHERE user_id = ?", userId);
        jdbc.update(
                "INSERT INTO audit_logs(actor_id, action, resource, result) VALUES (?,?,?,?)",
                userId,
                "MFA_DISABLE",
                "users/" + userId + "/mfa",
                "SUCCESS");
    }

    /** Regenerate backup codes; requires a valid TOTP (not a backup code). */
    @Transactional
    public Map<String, Object> regenerateBackupCodes(UUID userId, String totpCode) {
        Map<String, Object> row = load(userId);
        if (row == null || !Boolean.TRUE.equals(row.get("enabled"))) {
            throw new BusinessException("MFA_NOT_ENABLED", "MFA is not enabled", HttpStatus.BAD_REQUEST);
        }
        String secret = (String) row.get("totp_secret");
        if (!Totp.verify(secret, totpCode == null ? "" : totpCode.trim(), System.currentTimeMillis())) {
            throw new BusinessException("INVALID_MFA_CODE", "Invalid TOTP code", HttpStatus.UNAUTHORIZED);
        }
        List<String> codes = replaceBackupCodes(userId);
        jdbc.update(
                "INSERT INTO audit_logs(actor_id, action, resource, result) VALUES (?,?,?,?)",
                userId,
                "MFA_BACKUP_REGEN",
                "users/" + userId + "/mfa",
                "SUCCESS");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("backupCodes", codes);
        out.put("remaining", codes.size());
        return out;
    }

    public Map<String, Object> status(UUID userId) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("enabled", isEnabled(userId));
        out.put("backupCodesRemaining", countUnusedBackupCodes(userId));
        return out;
    }

    private List<String> replaceBackupCodes(UUID userId) {
        jdbc.update("DELETE FROM user_mfa_backup_codes WHERE user_id = ?", userId);
        List<String> plain = MfaBackupCodes.generate(BACKUP_CODE_COUNT);
        for (String code : plain) {
            jdbc.update(
                    """
                    INSERT INTO user_mfa_backup_codes (user_id, code_hash)
                    VALUES (?, ?)
                    """,
                    userId,
                    passwordEncoder.encode(MfaBackupCodes.normalize(code)));
        }
        return plain;
    }

    private boolean consumeBackupCode(UUID userId, String raw) {
        String normalized = MfaBackupCodes.normalize(raw);
        if (normalized.length() < 8) {
            return false;
        }
        List<Map<String, Object>> rows = jdbc.query(
                """
                SELECT id, code_hash FROM user_mfa_backup_codes
                WHERE user_id = ? AND used_at IS NULL
                ORDER BY id
                FOR UPDATE
                """,
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", rs.getLong("id"));
                    m.put("hash", rs.getString("code_hash"));
                    return m;
                },
                userId);
        for (Map<String, Object> row : rows) {
            String hash = (String) row.get("hash");
            if (passwordEncoder.matches(normalized, hash)) {
                int n = jdbc.update(
                        """
                        UPDATE user_mfa_backup_codes
                        SET used_at = NOW()
                        WHERE id = ? AND used_at IS NULL
                        """,
                        row.get("id"));
                return n == 1;
            }
        }
        return false;
    }

    private int countUnusedBackupCodes(UUID userId) {
        Integer n = jdbc.query(
                """
                SELECT COUNT(*) FROM user_mfa_backup_codes
                WHERE user_id = ? AND used_at IS NULL
                """,
                rs -> rs.next() ? rs.getInt(1) : 0,
                userId);
        return n == null ? 0 : n;
    }

    private Map<String, Object> load(UUID userId) {
        return jdbc.query(
                "SELECT totp_secret, enabled FROM user_mfa WHERE user_id = ?",
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    return Map.of(
                            "totp_secret", rs.getString("totp_secret"),
                            "enabled", rs.getBoolean("enabled"));
                },
                userId);
    }
}
