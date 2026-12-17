-- M83: LOCAL capital/withdraw/apply metadata (Binance-shaped). Mainnet signing remains disabled.

CREATE TABLE IF NOT EXISTS capital_withdraw_applies (
    ledger_tx_id       UUID PRIMARY KEY,
    account_id         UUID NOT NULL REFERENCES accounts(id),
    coin               VARCHAR(16) NOT NULL REFERENCES assets(code),
    address            VARCHAR(256) NOT NULL,
    address_tag        VARCHAR(128) NOT NULL DEFAULT '',
    network            VARCHAR(32) NOT NULL DEFAULT 'LOCAL',
    withdraw_order_id  VARCHAR(128) NOT NULL,
    wallet_type        SMALLINT NOT NULL DEFAULT 0,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_capital_withdraw_applies_account_order UNIQUE (account_id, withdraw_order_id),
    CONSTRAINT chk_withdraw_apply_wallet CHECK (wallet_type IN (0, 1))
);

CREATE INDEX IF NOT EXISTS idx_capital_withdraw_applies_account
    ON capital_withdraw_applies (account_id, created_at DESC);

COMMENT ON TABLE capital_withdraw_applies IS
    'LOCAL withdraw/apply projection; no mainnet custody or signing';
