-- M80: LOCAL Spot Convert (getQuote / acceptQuote). Rates are simulated, not live market.

CREATE TABLE IF NOT EXISTS convert_quotes (
    quote_id           VARCHAR(32) PRIMARY KEY,
    account_id         UUID NOT NULL REFERENCES accounts(id),
    user_id            UUID NOT NULL REFERENCES users(id),
    from_asset         VARCHAR(16) NOT NULL REFERENCES assets(code),
    to_asset           VARCHAR(16) NOT NULL REFERENCES assets(code),
    from_amount        NUMERIC(36, 18) NOT NULL,
    to_amount          NUMERIC(36, 18) NOT NULL,
    ratio              NUMERIC(36, 18) NOT NULL,
    inverse_ratio      NUMERIC(36, 18) NOT NULL,
    wallet_type        VARCHAR(32) NOT NULL DEFAULT 'SPOT',
    valid_until_ms     BIGINT NOT NULL,
    status             VARCHAR(16) NOT NULL DEFAULT 'OPEN',
    created_at_ms      BIGINT NOT NULL,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_convert_quotes_amounts CHECK (from_amount > 0 AND to_amount > 0),
    CONSTRAINT chk_convert_quotes_status CHECK (status IN ('OPEN', 'ACCEPTED', 'EXPIRED')),
    CONSTRAINT chk_convert_quotes_assets CHECK (from_asset <> to_asset)
);

CREATE INDEX IF NOT EXISTS idx_convert_quotes_account_status
    ON convert_quotes (account_id, status, valid_until_ms);

CREATE TABLE IF NOT EXISTS convert_orders (
    order_id           BIGSERIAL PRIMARY KEY,
    quote_id           VARCHAR(32) NOT NULL REFERENCES convert_quotes(quote_id),
    account_id         UUID NOT NULL REFERENCES accounts(id),
    user_id            UUID NOT NULL REFERENCES users(id),
    from_asset         VARCHAR(16) NOT NULL,
    to_asset           VARCHAR(16) NOT NULL,
    from_amount        NUMERIC(36, 18) NOT NULL,
    to_amount          NUMERIC(36, 18) NOT NULL,
    ratio              NUMERIC(36, 18) NOT NULL,
    inverse_ratio      NUMERIC(36, 18) NOT NULL,
    order_status       VARCHAR(32) NOT NULL DEFAULT 'SUCCESS',
    ledger_tx_id       UUID,
    create_time_ms     BIGINT NOT NULL,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_convert_orders_quote UNIQUE (quote_id)
);

CREATE INDEX IF NOT EXISTS idx_convert_orders_account_time
    ON convert_orders (account_id, create_time_ms DESC);

COMMENT ON TABLE convert_quotes IS
    'LOCAL Convert quotes; ratios from simulated BTC pivot rates, not live market';
