-- M9: user API keys for HMAC-signed requests (Binance Spot–style headers)
-- api_secret stored for LOCAL verify only; production must use KMS/HSM — never log secrets.

CREATE TABLE IF NOT EXISTS api_keys (
    id              UUID PRIMARY KEY,
    user_id         UUID NOT NULL REFERENCES users(id),
    api_key         VARCHAR(64) NOT NULL,
    api_secret      VARCHAR(128) NOT NULL,
    label           VARCHAR(64) NOT NULL DEFAULT '',
    permissions     VARCHAR(64) NOT NULL DEFAULT 'READ,TRADE',
    status          VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    revoked_at      TIMESTAMPTZ,
    last_used_at    TIMESTAMPTZ,
    CONSTRAINT uk_api_keys_key UNIQUE (api_key),
    CONSTRAINT ck_api_keys_status CHECK (status IN ('ACTIVE', 'REVOKED'))
);

CREATE INDEX IF NOT EXISTS idx_api_keys_user ON api_keys(user_id, status);
