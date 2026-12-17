-- M78: LOCAL Funding wallet + MAIN_FUNDING / FUNDING_MAIN transfers
-- Futures/margin universal transfer types remain unsupported.

CREATE TABLE IF NOT EXISTS asset_transfers (
    id               BIGSERIAL PRIMARY KEY,
    user_id          UUID NOT NULL REFERENCES users(id),
    from_account_id  UUID NOT NULL REFERENCES accounts(id),
    to_account_id    UUID NOT NULL REFERENCES accounts(id),
    transfer_type    VARCHAR(64) NOT NULL,
    asset_code       VARCHAR(16) NOT NULL REFERENCES assets(code),
    amount           NUMERIC(36, 18) NOT NULL,
    status           VARCHAR(16) NOT NULL DEFAULT 'CONFIRMED',
    ledger_tx_id     UUID,
    idempotency_key  VARCHAR(128) NOT NULL,
    created_at_ms    BIGINT NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_asset_transfers_idempotency UNIQUE (idempotency_key),
    CONSTRAINT chk_asset_transfers_amount CHECK (amount > 0),
    CONSTRAINT chk_asset_transfers_type CHECK (transfer_type IN ('MAIN_FUNDING', 'FUNDING_MAIN')),
    CONSTRAINT chk_asset_transfers_status CHECK (status IN ('CONFIRMED', 'FAILED', 'PENDING'))
);

CREATE INDEX IF NOT EXISTS idx_asset_transfers_user_time
    ON asset_transfers (user_id, created_at_ms DESC);

CREATE INDEX IF NOT EXISTS idx_asset_transfers_user_type_time
    ON asset_transfers (user_id, transfer_type, created_at_ms DESC);

COMMENT ON TABLE asset_transfers IS
    'LOCAL Spot↔Funding transfers (Binance MAIN_FUNDING / FUNDING_MAIN); futures types unsupported';
