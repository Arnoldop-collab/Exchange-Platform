-- M3: market symbols + OMS orders

CREATE TABLE IF NOT EXISTS symbols (
    symbol            VARCHAR(32) PRIMARY KEY,
    base_asset        VARCHAR(16) NOT NULL REFERENCES assets(code),
    quote_asset       VARCHAR(16) NOT NULL REFERENCES assets(code),
    price_scale       INT NOT NULL,
    qty_scale         INT NOT NULL,
    price_tick        NUMERIC(36, 18) NOT NULL,
    qty_step          NUMERIC(36, 18) NOT NULL,
    min_qty           NUMERIC(36, 18) NOT NULL,
    min_notional      NUMERIC(36, 18) NOT NULL,
    status            VARCHAR(16) NOT NULL DEFAULT 'TRADING',
    maker_fee_bps     INT NOT NULL DEFAULT 10,
    taker_fee_bps     INT NOT NULL DEFAULT 10,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS orders (
    id                 BIGSERIAL PRIMARY KEY,
    client_order_id    VARCHAR(64) NOT NULL,
    user_id            UUID NOT NULL REFERENCES users(id),
    account_id         UUID NOT NULL REFERENCES accounts(id),
    symbol             VARCHAR(32) NOT NULL REFERENCES symbols(symbol),
    side               VARCHAR(8) NOT NULL,
    ord_type           VARCHAR(16) NOT NULL,
    tif                VARCHAR(8) NOT NULL,
    price              NUMERIC(36, 18),
    orig_qty           NUMERIC(36, 18) NOT NULL,
    executed_qty       NUMERIC(36, 18) NOT NULL DEFAULT 0,
    cum_quote          NUMERIC(36, 18) NOT NULL DEFAULT 0,
    status             VARCHAR(32) NOT NULL,
    reservation_id     UUID,
    mode               VARCHAR(16) NOT NULL DEFAULT 'LOCAL',
    version            INT NOT NULL DEFAULT 0,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_orders_account_client UNIQUE (account_id, client_order_id),
    CONSTRAINT chk_orders_executed_qty CHECK (executed_qty >= 0 AND executed_qty <= orig_qty)
);

CREATE INDEX IF NOT EXISTS idx_orders_account_status ON orders(account_id, status);
CREATE INDEX IF NOT EXISTS idx_orders_symbol_status ON orders(symbol, status);

CREATE TABLE IF NOT EXISTS order_events (
    id           BIGSERIAL PRIMARY KEY,
    order_id     BIGINT NOT NULL REFERENCES orders(id),
    event_type   VARCHAR(32) NOT NULL,
    from_status  VARCHAR(32),
    to_status    VARCHAR(32) NOT NULL,
    payload      TEXT,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_order_events_order ON order_events(order_id, id);

INSERT INTO symbols (
    symbol, base_asset, quote_asset, price_scale, qty_scale,
    price_tick, qty_step, min_qty, min_notional, status, maker_fee_bps, taker_fee_bps
) VALUES
    ('BTCUSDT', 'BTC', 'USDT', 2, 6, 0.01, 0.000001, 0.00001, 5, 'TRADING', 10, 10),
    ('ETHUSDT', 'ETH', 'USDT', 2, 5, 0.01, 0.00001, 0.0001, 5, 'TRADING', 10, 10)
ON CONFLICT (symbol) DO NOTHING;
