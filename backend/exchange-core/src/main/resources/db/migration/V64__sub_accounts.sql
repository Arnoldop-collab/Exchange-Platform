-- M128: LOCAL virtual sub-accounts + deposit subAddress/subHisrec
-- Not a full Binance sub-account product; futures/margin enable remain out of scope.

CREATE TABLE IF NOT EXISTS sub_accounts (
    id               UUID PRIMARY KEY,
    master_user_id   UUID NOT NULL REFERENCES users(id),
    sub_user_id      UUID NOT NULL REFERENCES users(id),
    email            VARCHAR(320) NOT NULL,
    spot_account_id  UUID NOT NULL REFERENCES accounts(id),
    status           VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_sub_accounts_email UNIQUE (email),
    CONSTRAINT uk_sub_accounts_sub_user UNIQUE (sub_user_id),
    CONSTRAINT uk_sub_accounts_master_email UNIQUE (master_user_id, email),
    CONSTRAINT chk_sub_accounts_status CHECK (status IN ('ACTIVE', 'DISABLED'))
);

CREATE INDEX IF NOT EXISTS idx_sub_accounts_master
    ON sub_accounts (master_user_id, created_at DESC);

COMMENT ON TABLE sub_accounts IS
    'LOCAL virtual Spot sub-accounts under master; deposit address/history only';
