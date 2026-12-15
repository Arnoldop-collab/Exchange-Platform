-- M15: optional TOTP MFA (Binance-style 2FA). Secret never logged; LOCAL plaintext Base32 (KMS later).

CREATE TABLE IF NOT EXISTS user_mfa (
    user_id         UUID PRIMARY KEY REFERENCES users(id),
    totp_secret     VARCHAR(64) NOT NULL,
    enabled         BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    enabled_at      TIMESTAMPTZ,
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
