-- M49: opaque refresh tokens (SHA-256 hash at rest; plaintext shown once at issue)

CREATE TABLE IF NOT EXISTS auth_refresh_tokens (
    id            BIGSERIAL PRIMARY KEY,
    user_id       UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash    CHAR(64) NOT NULL,
    expires_at    TIMESTAMPTZ NOT NULL,
    revoked_at    TIMESTAMPTZ,
    replaced_by   BIGINT,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_auth_refresh_hash UNIQUE (token_hash)
);

CREATE INDEX IF NOT EXISTS idx_auth_refresh_user_active
    ON auth_refresh_tokens (user_id)
    WHERE revoked_at IS NULL;

COMMENT ON TABLE auth_refresh_tokens IS 'Rotating refresh tokens; store SHA-256 hex only';
