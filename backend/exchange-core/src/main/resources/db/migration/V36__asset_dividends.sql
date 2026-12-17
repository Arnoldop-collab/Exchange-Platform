-- M79: LOCAL asset dividend records (Binance Spot GET /sapi/v1/asset/assetDividend)

CREATE TABLE IF NOT EXISTS asset_dividends (
    id               BIGSERIAL PRIMARY KEY,
    account_id       UUID NOT NULL REFERENCES accounts(id),
    user_id          UUID NOT NULL REFERENCES users(id),
    asset_code       VARCHAR(16) NOT NULL REFERENCES assets(code),
    amount           NUMERIC(36, 18) NOT NULL,
    direction        SMALLINT NOT NULL,
    en_info          VARCHAR(256) NOT NULL DEFAULT '',
    div_time_ms      BIGINT NOT NULL,
    ledger_tx_id     UUID,
    idempotency_key  VARCHAR(128) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_asset_dividends_idempotency UNIQUE (idempotency_key),
    CONSTRAINT chk_asset_dividends_amount CHECK (amount > 0),
    CONSTRAINT chk_asset_dividends_direction CHECK (direction IN (1, -1))
);

CREATE INDEX IF NOT EXISTS idx_asset_dividends_account_time
    ON asset_dividends (account_id, div_time_ms DESC);

CREATE INDEX IF NOT EXISTS idx_asset_dividends_user_asset_time
    ON asset_dividends (user_id, asset_code, div_time_ms DESC);

COMMENT ON TABLE asset_dividends IS
    'LOCAL asset dividend / distribution records; mainnet airdrop custody not implied';
