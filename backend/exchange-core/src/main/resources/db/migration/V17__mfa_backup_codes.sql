-- M42: TOTP MFA one-time backup codes (hashed at rest; plaintext shown once at enable/regenerate)

CREATE TABLE IF NOT EXISTS user_mfa_backup_codes (
    id           BIGSERIAL PRIMARY KEY,
    user_id      UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    code_hash    VARCHAR(100) NOT NULL,
    used_at      TIMESTAMPTZ,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_mfa_backup_user_unused
    ON user_mfa_backup_codes (user_id)
    WHERE used_at IS NULL;

COMMENT ON TABLE user_mfa_backup_codes IS 'One-time MFA recovery codes; store BCrypt hashes only';
