package com.exchange.core.identity.mfa;

import com.exchange.core.common.api.BusinessException;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MfaService {

    private static final String ISSUER = "ExchangePlatform";

    private final JdbcTemplate jdbc;

    public MfaService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean isEnabled(UUID userId) {
        Boolean enabled = jdbc.query(
                "SELECT enabled FROM user_mfa WHERE user_id = ?",
                rs -> rs.next() ? rs.getBoolean(1) : null,
                userId);
        return Boolean.TRUE.equals(enabled);
    }

    public void assertTotpIfEnabled(UUID userId, String totpCode) {
        Map<String, Object> row = load(userId);
        if (row == null || !Boolean.TRUE.equals(row.get("enabled"))) {
            return;
        }
        if (totpCode == null || totpCode.isBlank()) {
            throw new BusinessException("MFA_REQUIRED", "TOTP code required", HttpStatus.UNAUTHORIZED);
        }
        String secret = (String) row.get("totp_secret");
        if (!Totp.verify(secret, totpCode.trim(), System.currentTimeMillis())) {
            throw new BusinessException("INVALID_MFA_CODE", "Invalid TOTP code", HttpStatus.UNAUTHORIZED);
        }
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
    public void enable(UUID userId, String totpCode) {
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
        jdbc.update(
                "INSERT INTO audit_logs(actor_id, action, resource, result) VALUES (?,?,?,?)",
                userId,
                "MFA_ENABLE",
                "users/" + userId + "/mfa",
                "SUCCESS");
    }

    @Transactional
    public void disable(UUID userId, String totpCode) {
        Map<String, Object> row = load(userId);
        if (row == null || !Boolean.TRUE.equals(row.get("enabled"))) {
            throw new BusinessException("MFA_NOT_ENABLED", "MFA is not enabled", HttpStatus.BAD_REQUEST);
        }
        String secret = (String) row.get("totp_secret");
        if (!Totp.verify(secret, totpCode == null ? "" : totpCode.trim(), System.currentTimeMillis())) {
            throw new BusinessException("INVALID_MFA_CODE", "Invalid TOTP code", HttpStatus.UNAUTHORIZED);
        }
        jdbc.update("DELETE FROM user_mfa WHERE user_id = ?", userId);
        jdbc.update(
                "INSERT INTO audit_logs(actor_id, action, resource, result) VALUES (?,?,?,?)",
                userId,
                "MFA_DISABLE",
                "users/" + userId + "/mfa",
                "SUCCESS");
    }

    public Map<String, Object> status(UUID userId) {
        return Map.of("enabled", isEnabled(userId));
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
