-- M93: LOCAL Convert limit orders (place / cancel / queryOpenOrders). No live RFQ.

CREATE TABLE IF NOT EXISTS convert_limit_orders (
    order_id              BIGSERIAL PRIMARY KEY,
    account_id            UUID NOT NULL REFERENCES accounts(id),
    user_id               UUID NOT NULL REFERENCES users(id),
    base_asset            VARCHAR(16) NOT NULL REFERENCES assets(code),
    quote_asset           VARCHAR(16) NOT NULL REFERENCES assets(code),
    side                  VARCHAR(8) NOT NULL,
    limit_price           NUMERIC(36, 18) NOT NULL,
    from_asset            VARCHAR(16) NOT NULL,
    to_asset              VARCHAR(16) NOT NULL,
    from_amount           NUMERIC(36, 18) NOT NULL,
    to_amount             NUMERIC(36, 18) NOT NULL,
    ratio                 NUMERIC(36, 18) NOT NULL,
    inverse_ratio         NUMERIC(36, 18) NOT NULL,
    expired_type          VARCHAR(8) NOT NULL,
    expired_timestamp_ms  BIGINT NOT NULL,
    status                VARCHAR(16) NOT NULL DEFAULT 'PROCESS',
    reservation_id        UUID,
    ledger_tx_id          UUID,
    create_time_ms        BIGINT NOT NULL,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_convert_limit_side CHECK (side IN ('BUY', 'SELL')),
    CONSTRAINT chk_convert_limit_status CHECK (status IN ('PROCESS', 'SUCCESS', 'CANCELED', 'EXPIRED')),
    CONSTRAINT chk_convert_limit_expired_type CHECK (expired_type IN ('1_D', '3_D', '7_D', '30_D')),
    CONSTRAINT chk_convert_limit_assets CHECK (base_asset <> quote_asset),
    CONSTRAINT chk_convert_limit_amounts CHECK (from_amount > 0 AND to_amount > 0 AND limit_price > 0)
);

CREATE INDEX IF NOT EXISTS idx_convert_limit_orders_account_status
    ON convert_limit_orders (account_id, status, create_time_ms DESC);

COMMENT ON TABLE convert_limit_orders IS
    'LOCAL Convert limit orders; filled against simulated BTC-pivot ratio, not live market RFQ';
